/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.microsoft.teams.bot.util;

import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.Authorization.CLIENT_SECRET;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TENANT_ID;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.platform.botframework.BotFrameworkServiceUrls;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotUtils {

    public static final String PROACTIVE_SERVICE_URL = "https://smba.trafficmanager.net/teams/";

    private static final Pattern CHANNEL_ID = Pattern.compile("19:[\\w.-]+@thread\\.(tacv2|skype)");
    private static final int MAX_CHANNEL_LINK_SEGMENTS = 5;
    private static final String NOT_A_CHANNEL_LINK =
        "This is not a link to a Microsoft Teams channel. In Teams, open the menu of the channel and copy its link.";
    private static final Set<String> TEAMS_AUTHORITIES = Set.of("teams.cloud.microsoft", "teams.microsoft.com");
    private static final int UNAUTHORIZED = 401;

    private MicrosoftTeamsBotUtils() {
    }

    public static <T> T executeWithToken(Supplier<T> supplier, Parameters connectionParameters) {
        return executeWithToken(supplier, connectionParameters, BotFrameworkTokens.getInstance());
    }

    public static String getActivitiesUrl(
        @Nullable String serviceUrl, String conversationId, @Nullable String replyToId) {

        String activitiesUrl = getConversationsUrl(serviceUrl) + "/" + toPathSegment(conversationId) + "/activities";

        return StringUtils.isBlank(replyToId) ? activitiesUrl : activitiesUrl + "/" + toPathSegment(replyToId);
    }

    public static String getChannelConversationId(@Nullable String channelLink) {
        if (StringUtils.isBlank(channelLink)) {
            throw new IllegalArgumentException("Enter the link of the Microsoft Teams channel.");
        }

        URI uri;

        try {
            uri = new URI(channelLink.trim());
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException(NOT_A_CHANNEL_LINK, exception);
        }

        String path = StringUtils.defaultString(uri.getRawPath());

        String[] segments = path.split("/", -1);

        if ("https".equalsIgnoreCase(uri.getScheme()) && isTeamsAuthority(uri.getRawAuthority()) &&
            path.startsWith("/l/channel/") && segments.length <= MAX_CHANNEL_LINK_SEGMENTS) {

            String channelId = URLDecoder.decode(segments[3], StandardCharsets.UTF_8);

            Matcher matcher = CHANNEL_ID.matcher(channelId);

            if (matcher.matches()) {
                return channelId;
            }
        }

        throw new IllegalArgumentException(NOT_A_CHANNEL_LINK);
    }

    public static String getConversationsUrl(@Nullable String serviceUrl) {
        if (serviceUrl == null || !BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)) {
            throw new IllegalArgumentException("This address is not a Microsoft Teams service address.");
        }

        String baseUrl = serviceUrl.endsWith("/") ? serviceUrl : serviceUrl + "/";

        return baseUrl + "v3/conversations";
    }

    static <T> T executeWithToken(
        Supplier<T> supplier, Parameters connectionParameters, BotFrameworkTokens botFrameworkTokens) {

        String tenantId = connectionParameters.getRequiredString(TENANT_ID);
        String clientId = connectionParameters.getRequiredString(CLIENT_ID);
        String clientSecret = connectionParameters.getRequiredString(CLIENT_SECRET);

        String accessToken = botFrameworkTokens.getToken(tenantId, clientId, clientSecret);

        try {
            return supplier.get();
        } catch (ProviderException exception) {
            if (!Objects.equals(exception.getStatusCode(), UNAUTHORIZED) ||
                !botFrameworkTokens.invalidateToken(tenantId, clientId, clientSecret, accessToken)) {

                throw exception;
            }
        }

        return supplier.get();
    }

    private static boolean isTeamsAuthority(@Nullable String authority) {
        return authority != null && TEAMS_AUTHORITIES.contains(authority.toLowerCase(Locale.ROOT));
    }

    private static String toPathSegment(String id) {
        if (id.isBlank() || id.equals(".") || id.equals("..")) {
            throw new IllegalArgumentException("The ID '%s' is not a Microsoft Teams ID.".formatted(id));
        }

        String encodedId = URLEncoder.encode(id, StandardCharsets.UTF_8);

        return encodedId.replace("+", "%20");
    }
}
