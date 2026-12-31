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

package com.bytechef.platform.ratelimit.web;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @author Ivica Cardic
 */
public class RequestLimitFilter extends OncePerRequestFilter {

    private static final Pattern A2A_PATH_PATTERN = Pattern.compile("^/api/automation/a2a/.+$", Pattern.DOTALL);
    private static final Pattern API_PATH_PATTERN = Pattern.compile(
        "^/api/(automation|embedded|platform)/v\\d+(/.*)?$", Pattern.DOTALL);
    private static final Pattern API_PLATFORM_PATH_PATTERN = Pattern.compile("^/api/o/.+$", Pattern.DOTALL);
    private static final Pattern MCP_PATH_PATTERN = Pattern.compile(
        "^/api/(automation|embedded|management)(/.+)?/mcp/?$", Pattern.DOTALL);
    private static final String MCP_TOOL_CALL_METHOD = "tools/call";

    private final RequestLimiter requestLimiter;

    @SuppressFBWarnings("EI")
    public RequestLimitFilter(RequestLimiter requestLimiter) {
        this.requestLimiter = requestLimiter;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse, FilterChain filterChain)
        throws ServletException, IOException {

        RequestLimitType requestLimitType = getRequestLimitType(httpServletRequest);

        if (requestLimitType == null || !isAuthenticated()) {
            filterChain.doFilter(httpServletRequest, httpServletResponse);

            return;
        }

        Long connectedUserId = getConnectedUserId();
        HttpServletRequest limitedHttpServletRequest = httpServletRequest;
        boolean charged = true;

        if (requestLimitType == RequestLimitType.MCP && isMcpLimited(connectedUserId)) {
            BufferedBodyHttpServletRequest bufferedBodyHttpServletRequest = new BufferedBodyHttpServletRequest(
                httpServletRequest);

            charged = isMcpToolCall(bufferedBodyHttpServletRequest.getBody());
            limitedHttpServletRequest = bufferedBodyHttpServletRequest;
        }

        if (charged) {
            RateLimitDecision rateLimitDecision = tryConsume(requestLimitType, connectedUserId);

            if (!rateLimitDecision.allowed()) {
                RequestLimitResponses.write(rateLimitDecision, httpServletResponse);

                return;
            }
        }

        filterChain.doFilter(limitedHttpServletRequest, httpServletResponse);
    }

    private static @Nullable Long getConnectedUserId() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        return authentication instanceof AbstractApiKeyAuthenticationToken apiKeyAuthenticationToken
            ? apiKeyAuthenticationToken.getConnectedUserId() : null;
    }

    private static String getPath(HttpServletRequest httpServletRequest) {
        String pathInfo = httpServletRequest.getPathInfo();
        String servletPath = httpServletRequest.getServletPath();

        return pathInfo == null ? servletPath : servletPath + pathInfo;
    }

    private static @Nullable RequestLimitType getRequestLimitType(HttpServletRequest httpServletRequest) {
        String path = getPath(httpServletRequest);

        if (matches(API_PATH_PATTERN, path)) {
            return RequestLimitType.API;
        }

        if (matches(API_PLATFORM_PATH_PATTERN, path)) {
            return RequestLimitType.SYNC;
        }

        if (!HttpMethod.POST.matches(httpServletRequest.getMethod())) {
            return null;
        }

        if (matches(A2A_PATH_PATTERN, path)) {
            return RequestLimitType.A2A;
        }

        return matches(MCP_PATH_PATTERN, path) ? RequestLimitType.MCP : null;
    }

    private static boolean isAuthenticated() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        return authentication != null && authentication.isAuthenticated() &&
            !(authentication instanceof AnonymousAuthenticationToken);
    }

    private boolean isMcpLimited(@Nullable Long connectedUserId) {
        return requestLimiter.isLimited(RequestLimitType.MCP) ||
            (connectedUserId != null && requestLimiter.isLimited(RequestLimitType.CONNECTED_USER));
    }

    private static boolean isMcpToolCall(String body) {
        try {
            Map<String, ?> jsonRpcMessage = JsonUtils.readMap(body);

            return MCP_TOOL_CALL_METHOD.equals(jsonRpcMessage.get("method"));
        } catch (RuntimeException runtimeException) {
            return true;
        }
    }

    private static boolean matches(Pattern pattern, String path) {
        Matcher matcher = pattern.matcher(path);

        return matcher.matches();
    }

    private RateLimitDecision tryConsume(RequestLimitType requestLimitType, @Nullable Long connectedUserId) {
        if (connectedUserId != null) {
            RateLimitDecision rateLimitDecision = requestLimiter.tryConsumeConnectedUser(connectedUserId);

            if (!rateLimitDecision.allowed()) {
                return rateLimitDecision;
            }
        }

        return requestLimiter.tryConsume(requestLimitType);
    }
}
