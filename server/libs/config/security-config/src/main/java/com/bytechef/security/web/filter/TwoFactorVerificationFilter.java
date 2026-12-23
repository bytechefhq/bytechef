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

package com.bytechef.security.web.filter;

import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TwoFactorAuthentication;
import com.bytechef.security.web.authentication.TwoFactorSuccessHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Handles {@code POST /api/mfa/verify} requests. Reads the TOTP code from the request body, verifies it against the
 * user's stored secret, and restores the primary authentication, returns 400 when the code is wrong, or returns 429
 * when verification is locked. The persistent login requested at sign-in is issued only after the code is verified.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.security.two-factor-authentication", name = "enabled", havingValue = "true")
@ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
public class TwoFactorVerificationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorVerificationFilter.class);

    private final ObjectMapper objectMapper;
    private final TwoFactorSuccessHandler twoFactorSuccessHandler;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    TwoFactorVerificationFilter(
        ObjectMapper objectMapper, TwoFactorSuccessHandler twoFactorSuccessHandler,
        UserService userService) {

        this.objectMapper = objectMapper;
        this.twoFactorSuccessHandler = twoFactorSuccessHandler;
        this.userService = userService;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        if (!isMfaVerifyRequest(request)) {
            filterChain.doFilter(request, response);

            return;
        }

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (!(authentication instanceof TwoFactorAuthentication twoFactorAuthentication)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());

            return;
        }

        String code = extractCode(request);

        if (code == null) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());

            return;
        }

        Object principal = twoFactorAuthentication.getPrimary()
            .getPrincipal();

        if (!(principal instanceof UserDetails userDetails)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());

            return;
        }

        boolean valid;

        try {
            valid = verifyTotpCode(request, userDetails.getUsername(), code);
        } catch (TotpLockedException totpLockedException) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

            objectMapper.writeValue(
                response.getOutputStream(),
                Map.of(
                    "title", "Verification locked", "detail", totpLockedException.getMessage(), "status",
                    HttpStatus.TOO_MANY_REQUESTS.value()));

            return;
        }

        if (valid) {
            securityContext.setAuthentication(twoFactorAuthentication.getPrimary());

            new HttpSessionSecurityContextRepository().saveContext(securityContext, request, response);

            try {
                twoFactorSuccessHandler.onTwoFactorSuccess(
                    request, response, twoFactorAuthentication.getPrimary());
            } catch (RuntimeException exception) {
                log.error("Failed to issue the persistent login of a verified two-factor sign-in", exception);
            }

            response.setStatus(HttpStatus.OK.value());
        } else {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
        }
    }

    private String extractCode(HttpServletRequest request) throws IOException {
        JsonNode jsonNode = objectMapper.readTree(request.getInputStream());

        JsonNode codeNode = jsonNode.get("code");

        if (codeNode != null && codeNode.isTextual()) {
            return codeNode.asText();
        }

        return null;
    }

    private boolean verifyTotpCode(HttpServletRequest request, String login, String code) {
        HttpSession session = request.getSession(false);

        if (session == null || !(session.getAttribute(TenantConstants.CURRENT_TENANT_ID) instanceof String tenantId)) {
            return userService.verifyTotpCode(login, code);
        }

        String currentTenantId = TenantContext.getCurrentTenantId();

        try {
            TenantContext.setCurrentTenantId(tenantId);

            return userService.verifyTotpCode(login, code);
        } finally {
            TenantContext.setCurrentTenantId(currentTenantId);
        }
    }

    private boolean isMfaVerifyRequest(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod()) && "/api/mfa/verify".equals(request.getServletPath());
    }
}
