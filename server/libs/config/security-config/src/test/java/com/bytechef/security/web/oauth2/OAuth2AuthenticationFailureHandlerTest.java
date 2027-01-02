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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

/**
 * @author Ivica Cardic
 */
class OAuth2AuthenticationFailureHandlerTest {

    @ParameterizedTest
    @CsvSource({
        "account_not_found,true", "account_not_linked,true", "email_not_verified,true", "email_unavailable,true",
        "organization_exists,true", "registration_busy,true", "sign_up_disabled,true", "sign_in_failed,false"
    })
    void testOnlyKnownReasonsReachTheLoginPage(String errorCode, boolean known) {
        OAuth2AuthenticationException exception = new OAuth2AuthenticationException(errorCode);

        assertThat(OAuth2AuthenticationFailureHandler.getRedirectUrl(new MockHttpServletRequest(), exception))
            .isEqualTo("/login?error=oauth2" + (known ? "&reason=" + errorCode : ""));
    }

    @ParameterizedTest
    @CsvSource({
        "account_already_linked,account_already_linked", "identity_already_linked,identity_already_linked",
        "link_expired,link_expired", "link_not_allowed,link_not_allowed", "access_denied,cancelled"
    })
    void testRefusedLinkReturnsToTheProfile(String errorCode, String reason) {
        MockHttpServletRequest request = new MockHttpServletRequest();

        request.setAttribute(SocialAccountLink.LINK_ATTRIBUTE, new SocialAccountLink.LinkRequest(null));

        assertThat(
            OAuth2AuthenticationFailureHandler.getRedirectUrl(request, new OAuth2AuthenticationException(errorCode)))
                .isEqualTo("/oauth2/redirect?link=" + reason);
    }
}
