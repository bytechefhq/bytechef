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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TwoFactorAuthentication;
import com.bytechef.security.web.authentication.TwoFactorSuccessHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
class TwoFactorVerificationFilterTest {

    private static final String CODE = "123456";
    private static final String LOGIN = "user";

    private final TwoFactorSuccessHandler twoFactorSuccessHandler = mock(
        TwoFactorSuccessHandler.class);
    private final UserService userService = mock(UserService.class);
    private final TwoFactorVerificationFilter twoFactorVerificationFilter = new TwoFactorVerificationFilter(
        new ObjectMapper(), twoFactorSuccessHandler, userService);

    private Authentication primaryAuthentication;
    private TwoFactorAuthentication twoFactorAuthentication;

    @BeforeEach
    void beforeEach() {
        primaryAuthentication = new UsernamePasswordAuthenticationToken(
            new User(LOGIN, "n/a", List.of()), null, List.of());
        twoFactorAuthentication = new TwoFactorAuthentication(primaryAuthentication);

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(twoFactorAuthentication);

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testLockedUserStaysUnauthenticated() throws Exception {
        when(userService.verifyTotpCode(LOGIN, CODE)).thenThrow(new TotpLockedException());

        MockHttpServletResponse response = verify();

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString()).contains("Try again later");
        assertThat(getCurrentAuthentication()).isSameAs(twoFactorAuthentication);

        verifyNoInteractions(twoFactorSuccessHandler);
    }

    @Test
    void testInvalidCodeStaysUnauthenticated() throws Exception {
        when(userService.verifyTotpCode(LOGIN, CODE)).thenReturn(false);

        MockHttpServletResponse response = verify();

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(getCurrentAuthentication()).isSameAs(twoFactorAuthentication);

        verifyNoInteractions(twoFactorSuccessHandler);
    }

    @Test
    void testCodeIsVerifiedInTheTenantOfTheSession() throws Exception {
        List<String> tenantIds = new ArrayList<>();

        when(userService.verifyTotpCode(LOGIN, CODE)).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            throw new TotpLockedException();
        });

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, "000002");

        MockHttpServletResponse response = verify(session);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(tenantIds).containsExactly("000002");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testCodeWithoutAPendingSignInIsUnauthorized() throws Exception {
        SecurityContextHolder.clearContext();

        MockHttpServletResponse response = verify();

        assertThat(response.getStatus()).isEqualTo(401);

        verifyNoInteractions(twoFactorSuccessHandler, userService);
    }

    @Test
    void testValidCodeRestoresThePrimaryAuthentication() throws Exception {
        when(userService.verifyTotpCode(LOGIN, CODE)).thenReturn(true);

        MockHttpServletResponse response = verify();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(getCurrentAuthentication()).isSameAs(primaryAuthentication);

        Mockito.verify(twoFactorSuccessHandler)
            .onTwoFactorSuccess(any(), any(), same(primaryAuthentication));
    }

    @Test
    void testFailedPersistentLoginKeepsTheVerifiedSignIn() throws Exception {
        when(userService.verifyTotpCode(LOGIN, CODE)).thenReturn(true);
        doThrow(new IllegalStateException("persistent login failed")).when(twoFactorSuccessHandler)
            .onTwoFactorSuccess(any(), any(), any());

        MockHttpServletResponse response = verify();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(getCurrentAuthentication()).isSameAs(primaryAuthentication);
    }

    private static Authentication getCurrentAuthentication() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        return securityContext.getAuthentication();
    }

    private MockHttpServletResponse verify() throws Exception {
        return verify(new MockHttpSession());
    }

    private MockHttpServletResponse verify(MockHttpSession session) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/mfa/verify");
        MockHttpServletResponse response = new MockHttpServletResponse();

        request.setServletPath("/api/mfa/verify");
        request.setSession(session);
        request.setContent(("{\"code\":\"" + CODE + "\"}").getBytes(StandardCharsets.UTF_8));

        twoFactorVerificationFilter.doFilter(request, response, new MockFilterChain());

        return response;
    }
}
