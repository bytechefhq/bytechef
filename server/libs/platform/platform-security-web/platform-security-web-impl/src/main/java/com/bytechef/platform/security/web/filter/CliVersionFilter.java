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

package com.bytechef.platform.security.web.filter;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @author Ivica Cardic
 */
@Component
@Order(CliVersionFilter.ORDER)
public class CliVersionFilter extends OncePerRequestFilter {

    static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

    static final String CLI_VERSION_HEADER = "X-ByteChef-Cli-Version";

    private final String minimumVersion;

    public CliVersionFilter(ApplicationProperties applicationProperties) {
        ApplicationProperties.Cli cli = applicationProperties.getCli();

        this.minimumVersion = cli.getMinimumVersion();
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        String clientVersion = request.getHeader(CLI_VERSION_HEADER);

        if (isRefused(clientVersion)) {
            sendUpgradeRequired(response, clientVersion);

            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isRefused(String clientVersion) {
        if (StringUtils.isBlank(clientVersion) || StringUtils.isBlank(minimumVersion)) {
            return false;
        }

        int[] clientParts = parse(clientVersion);
        int[] minimumParts = parse(minimumVersion);

        if (clientParts == null || minimumParts == null) {
            return false;
        }

        int length = Math.max(clientParts.length, minimumParts.length);

        for (int index = 0; index < length; index++) {
            int clientPart = index < clientParts.length ? clientParts[index] : 0;
            int minimumPart = index < minimumParts.length ? minimumParts[index] : 0;

            if (clientPart != minimumPart) {
                return clientPart < minimumPart;
            }
        }

        return false;
    }

    private static int[] parse(String version) {
        String trimmedVersion = version.trim();
        int suffixIndex = trimmedVersion.indexOf('-');

        if (suffixIndex >= 0) {
            trimmedVersion = trimmedVersion.substring(0, suffixIndex);
        }

        String[] parts = trimmedVersion.split("\\.", -1);
        int[] numbers = new int[parts.length];

        for (int index = 0; index < parts.length; index++) {
            if (!StringUtils.isNumeric(parts[index])) {
                return null;
            }

            try {
                numbers[index] = Integer.parseInt(parts[index]);
            } catch (NumberFormatException numberFormatException) {
                return null;
            }
        }

        return numbers;
    }

    @SuppressFBWarnings("XSS_SERVLET")
    private void sendUpgradeRequired(HttpServletResponse response, String clientVersion) throws IOException {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.UPGRADE_REQUIRED,
            "This ByteChef server needs the bytechef CLI %s or later; you have %s. ".formatted(
                minimumVersion, clientVersion.trim()) + "Update it with `brew upgrade bytechef`.");

        problemDetail.setTitle(HttpStatus.UPGRADE_REQUIRED.getReasonPhrase());

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("title", problemDetail.getTitle());
        body.put("status", problemDetail.getStatus());
        body.put("detail", problemDetail.getDetail());

        response.setStatus(HttpStatus.UPGRADE_REQUIRED.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        response.getWriter()
            .write(JsonUtils.write(body));
    }
}
