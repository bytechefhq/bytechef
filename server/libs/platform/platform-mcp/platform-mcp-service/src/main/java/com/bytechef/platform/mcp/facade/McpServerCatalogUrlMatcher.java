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

package com.bytechef.platform.mcp.facade;

import com.bytechef.platform.configuration.dto.McpServerCatalogEntryDTO;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class McpServerCatalogUrlMatcher {

    private static final Pattern URL_PARAMETER_PATTERN = Pattern.compile("\\{[^{}/]+}");
    private static final String URL_PARAMETER_VALUE_REGEX = "[^/]+";

    private McpServerCatalogUrlMatcher() {
    }

    static boolean matches(McpServerCatalogEntryDTO mcpServerCatalogEntry, @Nullable String url) {
        String catalogUrl = mcpServerCatalogEntry.url();

        if (catalogUrl == null || url == null) {
            return false;
        }

        Pattern catalogUrlPattern = toPattern(normalize(catalogUrl));

        Matcher matcher = catalogUrlPattern.matcher(normalize(url));

        return matcher.matches();
    }

    private static String normalize(String url) {
        String normalizedUrl = url.trim();

        if (normalizedUrl.endsWith("/")) {
            normalizedUrl = normalizedUrl.substring(0, normalizedUrl.length() - 1);
        }

        int schemeSeparatorIndex = normalizedUrl.indexOf("://");

        if (schemeSeparatorIndex < 0) {
            return normalizedUrl;
        }

        int pathIndex = normalizedUrl.indexOf('/', schemeSeparatorIndex + 3);

        if (pathIndex < 0) {
            pathIndex = normalizedUrl.length();
        }

        String schemeAndHost = normalizedUrl.substring(0, pathIndex);

        return schemeAndHost.toLowerCase(Locale.ROOT) + normalizedUrl.substring(pathIndex);
    }

    private static Pattern toPattern(String catalogUrl) {
        StringBuilder sb = new StringBuilder();

        Matcher urlParameterMatcher = URL_PARAMETER_PATTERN.matcher(catalogUrl);

        int literalStartIndex = 0;

        while (urlParameterMatcher.find()) {
            sb.append(Pattern.quote(catalogUrl.substring(literalStartIndex, urlParameterMatcher.start())));
            sb.append(URL_PARAMETER_VALUE_REGEX);

            literalStartIndex = urlParameterMatcher.end();
        }

        sb.append(Pattern.quote(catalogUrl.substring(literalStartIndex)));

        return Pattern.compile(sb.toString());
    }
}
