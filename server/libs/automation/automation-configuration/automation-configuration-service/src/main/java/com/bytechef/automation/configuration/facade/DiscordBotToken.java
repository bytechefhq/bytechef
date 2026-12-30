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

package com.bytechef.automation.configuration.facade;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.connection.domain.Connection;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class DiscordBotToken {

    private static final Pattern BOT_ID_PATTERN = Pattern.compile("\\d+");
    private static final String TOKEN = "token";

    private DiscordBotToken() {
    }

    static @Nullable String getBotId(Connection connection) {
        Map<String, ?> parameters = connection.getParameters();

        if (!(parameters.get(TOKEN) instanceof String token)) {
            return null;
        }

        String strippedToken = token.strip();

        int separatorIndex = strippedToken.indexOf('.');

        if (separatorIndex < 1) {
            return null;
        }

        try {
            byte[] bytes = EncodingUtils.urlDecodeBase64FromString(strippedToken.substring(0, separatorIndex));

            String botId = new String(bytes, StandardCharsets.UTF_8);

            Matcher matcher = BOT_ID_PATTERN.matcher(botId);

            return matcher.matches() ? botId : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
