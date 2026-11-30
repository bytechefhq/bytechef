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

package com.bytechef.platform.oauth2.client;

import static com.bytechef.component.definition.Authorization.TOKEN_ENDPOINT_AUTH_METHOD_NONE;

import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Oauth2.ClientMetadataDocument.Mode;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class OAuth2ClientMetadataDocument {

    public static final String PATH = "/client-metadata.json";

    private static final long AVAILABILITY_TTL_NANOS = TimeUnit.MINUTES.toNanos(5);

    private final @Nullable String baseUrl;
    private final @Nullable String documentUrl;
    private final Mode mode;
    private final @Nullable String redirectUri;

    private volatile @Nullable Availability availability;

    public OAuth2ClientMetadataDocument(ApplicationProperties applicationProperties) {
        ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

        ApplicationProperties.Oauth2.ClientMetadataDocument clientMetadataDocument =
            oauth2.getClientMetadataDocument();

        Mode configuredMode = clientMetadataDocument == null ? null : clientMetadataDocument.getMode();

        this.mode = configuredMode == null ? Mode.AUTO : configuredMode;
        this.redirectUri = oauth2.getRedirectUri();
        this.baseUrl = mode == Mode.DISABLED ? null : normalizeBaseUrl(applicationProperties.getPublicUrl());
        this.documentUrl = baseUrl == null ? null : baseUrl + PATH;
    }

    public Optional<Map<String, Object>> fetchDocument() {
        if (baseUrl == null || documentUrl == null || redirectUri == null) {
            return Optional.empty();
        }

        Map<String, Object> document = new LinkedHashMap<>();

        document.put("client_id", documentUrl);
        document.put("client_name", "ByteChef");
        document.put("client_uri", baseUrl);
        document.put("redirect_uris", List.of(redirectUri));
        document.put("grant_types", List.of("authorization_code", "refresh_token"));
        document.put("response_types", List.of("code"));
        document.put("token_endpoint_auth_method", TOKEN_ENDPOINT_AUTH_METHOD_NONE);

        return Optional.of(document);
    }

    public Optional<String> fetchSignInClientId() {
        if (documentUrl == null || !isHttps(redirectUri)) {
            return Optional.empty();
        }

        if (mode == Mode.ENABLED) {
            return Optional.of(documentUrl);
        }

        Availability currentAvailability = availability;
        long now = System.nanoTime();

        if (currentAvailability == null || now - currentAvailability.checkedAtNanos() > AVAILABILITY_TTL_NANOS) {
            currentAvailability = new Availability(isPublic(documentUrl) && isPublic(redirectUri), now);

            availability = currentAvailability;
        }

        return currentAvailability.available() ? Optional.of(documentUrl) : Optional.empty();
    }

    static @Nullable String normalizeBaseUrl(@Nullable String publicUrl) {
        if (publicUrl == null || publicUrl.isBlank()) {
            return null;
        }

        URI uri;

        try {
            uri = URI.create(publicUrl.strip());
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }

        String host = uri.getHost();

        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getRawUserInfo() != null ||
            uri.getRawQuery() != null || uri.getRawFragment() != null) {

            return null;
        }

        String path = stripTrailingSlashes(uri.getRawPath() == null ? "" : uri.getRawPath());

        for (String segment : path.split("/")) {
            if (segment.equals(".") || segment.equals("..")) {
                return null;
            }
        }

        int port = uri.getPort();

        String authority = host.toLowerCase(Locale.ROOT) + (port == -1 || port == 443 ? "" : ":" + port);

        return "https://" + authority + path;
    }

    private static boolean isHttps(@Nullable String url) {
        return url != null && url.regionMatches(true, 0, "https://", 0, "https://".length());
    }

    private static boolean isPublic(String url) {
        try {
            UrlValidatorUtils.validate(url, Set.of(), true);

            return true;
        } catch (UrlValidationException urlValidationException) {
            return false;
        }
    }

    private static String stripTrailingSlashes(String value) {
        int end = value.length();

        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }

        return value.substring(0, end);
    }

    private record Availability(boolean available, long checkedAtNanos) {
    }
}
