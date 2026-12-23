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

package com.bytechef.config.web.filter;

import com.bytechef.config.ApplicationProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers 404 to the API of a disabled part of the platform (Automation or Embedded), before authentication.
 *
 * <p>
 * When Automation is disabled, only its public endpoints (public API, API Platform, MCP and A2A servers) are closed.
 * Its internal API stays open because Embedded's Automations pages are built on it, and so do public asset file links.
 * GraphQL is shared by both parts and is never closed.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DisabledPlatformTypeFilter extends OncePerRequestFilter {

    private static final String PROTECTED_RESOURCE_METADATA_PREFIX = "^(/\\.well-known/oauth-protected-resource)?";
    private static final Pattern AUTOMATION_PUBLIC_PATH_PATTERN = Pattern.compile(
        PROTECTED_RESOURCE_METADATA_PREFIX +
            "(/api/automation/(v\\d+|a2a)(/.*)?|/api/automation/[^/]+/mcp/?|/api/o(/.*)?)$",
        Pattern.DOTALL);
    private static final Pattern EMBEDDED_PATH_PATTERN = Pattern.compile(
        PROTECTED_RESOURCE_METADATA_PREFIX + "/api/embedded(/.*)?$", Pattern.DOTALL);

    private final boolean automationEnabled;
    private final boolean embeddedEnabled;

    public DisabledPlatformTypeFilter(ApplicationProperties applicationProperties) {
        ApplicationProperties.Automation automation = applicationProperties.getAutomation();
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.automationEnabled = automation.isEnabled();
        this.embeddedEnabled = embedded.isEnabled();
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (automationEnabled && embeddedEnabled) {
            return true;
        }

        String path = getPath(request);

        return (automationEnabled || !matches(AUTOMATION_PUBLIC_PATH_PATTERN, path)) &&
            (embeddedEnabled || !matches(EMBEDDED_PATH_PATTERN, path));
    }

    private static String getPath(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();

        return pathInfo == null ? request.getServletPath() : request.getServletPath() + pathInfo;
    }

    private static boolean matches(Pattern pattern, String path) {
        Matcher matcher = pattern.matcher(path);

        return matcher.matches();
    }
}
