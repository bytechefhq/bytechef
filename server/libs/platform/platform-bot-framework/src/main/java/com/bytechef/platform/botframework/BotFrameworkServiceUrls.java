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

package com.bytechef.platform.botframework;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class BotFrameworkServiceUrls {

    private static final String PROACTIVE_SEND_PREFIX = "https://smba.trafficmanager.net/";
    private static final Pattern PLAIN_PATH_PATTERN = Pattern.compile("[A-Za-z0-9_/-]+");

    private BotFrameworkServiceUrls() {
    }

    public static boolean isAllowedForProactiveSend(@Nullable String serviceUrl) {
        if (serviceUrl == null || !serviceUrl.startsWith(PROACTIVE_SEND_PREFIX)) {
            return false;
        }

        String path = serviceUrl.substring(PROACTIVE_SEND_PREFIX.length());
        Matcher matcher = PLAIN_PATH_PATTERN.matcher(path);

        return matcher.matches() && !path.startsWith("/") && !path.contains("//");
    }
}
