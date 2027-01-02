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

package com.bytechef.security.web.oauth2;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * OAuth2 authentication failure handler. Redirects to the login page with an error indicator.
 *
 * @author Ivica Cardic
 */
public class OAuth2AuthenticationFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationFailureHandler.class);

    @Override
    @SuppressFBWarnings("UNVALIDATED_REDIRECT")
    public void onAuthenticationFailure(
        HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
        throws IOException {

        log.debug("Social sign-in failed", exception);

        response.sendRedirect(getRedirectUrl(request, exception));
    }

    public static String getRedirectUrl(HttpServletRequest request, AuthenticationException exception) {
        Optional<String> reasonOptional = fetchReason(exception);

        if (SocialAccountLink.isRequested(request)) {
            return SocialAccountLink
                .getFailureRedirectUrl(isCancelled(exception) ? "cancelled" : reasonOptional.orElse(null));
        }

        return "/login?error=oauth2" + reasonOptional.map(reason -> "&reason=" + reason)
            .orElse("");
    }

    private static boolean isCancelled(AuthenticationException exception) {
        if (!(exception instanceof OAuth2AuthenticationException oAuth2AuthenticationException)) {
            return false;
        }

        OAuth2Error oAuth2Error = oAuth2AuthenticationException.getError();

        return OAuth2ErrorCodes.ACCESS_DENIED.equals(oAuth2Error.getErrorCode());
    }

    private static Optional<String> fetchReason(AuthenticationException exception) {
        if (!(exception instanceof OAuth2AuthenticationException oAuth2AuthenticationException)) {
            return Optional.empty();
        }

        OAuth2Error oAuth2Error = oAuth2AuthenticationException.getError();

        return SocialLoginErrorCode.fetchByCode(oAuth2Error.getErrorCode())
            .map(SocialLoginErrorCode::getCode);
    }
}
