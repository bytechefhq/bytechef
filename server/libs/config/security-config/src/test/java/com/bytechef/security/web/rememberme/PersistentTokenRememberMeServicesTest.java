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

package com.bytechef.security.web.rememberme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.web.config.TwoFactorAuthenticationCustomizer;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.PersistentTokenService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.web.authentication.LoginUserDetailsLoader;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.oauth2.SocialOAuth2User;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.AbstractRememberMeServices;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @author Ivica Cardic
 */
class PersistentTokenRememberMeServicesTest {

    private static final String LOGIN = "jane";
    private static final String FIRST_TENANT_ID = "000002";
    private static final String SECOND_TENANT_ID = "000003";
    private static final String SERIES = "series";
    private static final String TOKEN_VALUE = "token-value";

    private final PersistentTokenService persistentTokenService = mock(PersistentTokenService.class);
    private final List<String> savedTokenTenantIds = new ArrayList<>();
    private final List<PersistentToken> savedTokens = new ArrayList<>();
    private final TenantService tenantService = mock(TenantService.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<TwoFactorAuthenticationCustomizer> twoFactorAuthenticationCustomizerProvider = mock(
        ObjectProvider.class);
    private final UserDetailsService userDetailsService = mock(
        UserDetailsService.class, withSettings().extraInterfaces(LoginUserDetailsLoader.class));
    private final UserService userService = mock(UserService.class);
    private PersistentTokenRememberMeServices persistentTokenRememberMeServices;

    @BeforeEach
    void beforeEach() {
        RememberMeKey rememberMeKey = mock(RememberMeKey.class);

        when(rememberMeKey.getKey()).thenReturn("remember-me-test-key");

        persistentTokenRememberMeServices = new PersistentTokenRememberMeServices(
            rememberMeKey, userDetailsService, persistentTokenService, tenantService,
            twoFactorAuthenticationCustomizerProvider);

        ApplicationContext applicationContext = mock(ApplicationContext.class);

        when(applicationContext.getBean(UserService.class)).thenReturn(userService);

        persistentTokenRememberMeServices.setApplicationContext(applicationContext);

        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(
            invocation -> Optional.of(createUser(TenantContext.getCurrentTenantId())));
        when(userService.fetchUser(anyLong())).thenAnswer(
            invocation -> Optional.of(createUser(TenantContext.getCurrentTenantId())));

        when(persistentTokenService.refresh(any(PersistentToken.class))).thenAnswer(invocation -> {
            savedTokens.add(invocation.getArgument(0));
            savedTokenTenantIds.add(TenantContext.getCurrentTenantId());

            return true;
        });

        doAnswer(invocation -> {
            savedTokens.add(invocation.getArgument(0));
            savedTokenTenantIds.add(TenantContext.getCurrentTenantId());

            return null;
        }).when(persistentTokenService)
            .save(any(PersistentToken.class));

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserLogin(LOGIN)).thenReturn(List.of(FIRST_TENANT_ID, SECOND_TENANT_ID));
    }

    @Test
    void testAutoLoginReplayedWithinTheUpgradeWindowSucceedsForTheSameTenant() {
        mockStoredToken();

        String[] cookieTokens = {
            SERIES, TOKEN_VALUE, FIRST_TENANT_ID
        };

        persistentTokenRememberMeServices.processAutoLoginCookie(
            cookieTokens, createAutoLoginRequest(), new MockHttpServletResponse());

        UserDetails userDetails = persistentTokenRememberMeServices.processAutoLoginCookie(
            cookieTokens, createAutoLoginRequest(), new MockHttpServletResponse());

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
    }

    @Test
    void testAutoLoginWithTheOldTokenSucceedsAfterTheRefreshedTokenWasAlreadyPresented() {
        mockStoredToken();

        persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, createAutoLoginRequest(), new MockHttpServletResponse());

        String refreshedTokenValue = savedTokens.getFirst()
            .getTokenValue();

        persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, refreshedTokenValue, FIRST_TENANT_ID
            }, createAutoLoginRequest(), new MockHttpServletResponse());

        UserDetails userDetails = persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, createAutoLoginRequest(), new MockHttpServletResponse());

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        verify(persistentTokenService, never()).delete(anyString());
    }

    @Test
    void testAutoLoginWithTheRefreshedTokenWithinTheUpgradeWindowDoesNotRefreshItAgain() {
        mockStoredToken();

        MockHttpServletResponse firstResponse = new MockHttpServletResponse();

        persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, createAutoLoginRequest(), firstResponse);

        String refreshedTokenValue = savedTokens.getFirst()
            .getTokenValue();

        MockHttpServletResponse secondResponse = new MockHttpServletResponse();

        UserDetails userDetails = persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, refreshedTokenValue, FIRST_TENANT_ID
            }, createAutoLoginRequest(), secondResponse);

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        assertThat(savedTokens).hasSize(1);
        assertThat(savedTokens.getFirst()
            .getTokenValue()).isEqualTo(refreshedTokenValue);
        assertThat(getRememberMeCookies(secondResponse)).isEmpty();
    }

    @Test
    void testAutoLoginReplayedWithinTheUpgradeWindowIsRejectedForAnotherTenant() {
        mockStoredToken();

        persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, createAutoLoginRequest(), new MockHttpServletResponse());

        MockHttpServletRequest request = createAutoLoginRequest();

        assertThatThrownBy(() -> persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, SECOND_TENANT_ID
            }, request, new MockHttpServletResponse()))
                .isInstanceOf(RememberMeAuthenticationException.class);

        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testAutoLoginLoadsTheOwnerOfTheTokenByLogin() {
        mockStoredToken();

        for (int i = 0; i < 2; i++) {
            UserDetails userDetails = persistentTokenRememberMeServices.processAutoLoginCookie(
                new String[] {
                    SERIES, TOKEN_VALUE, FIRST_TENANT_ID
                }, createAutoLoginRequest(), new MockHttpServletResponse());

            assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        }

        verify((LoginUserDetailsLoader) userDetailsService, times(2)).loadUserByLogin(FIRST_TENANT_ID, LOGIN);
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void testAutoLoginWithoutUserAgentStoresTheRefreshedToken() {
        mockStoredToken();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/account");

        UserDetails userDetails = persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, request, new MockHttpServletResponse());

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        assertThat(savedTokens).hasSize(1);
        assertThat(savedTokens.getFirst()
            .getUserAgent()).isNull();
    }

    @Test
    void testLoginSuccessIssuesTheTokenInTheTenantTheUserWasAuthenticatedAgainst() {
        MockHttpServletRequest request = createRememberMeRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(
            request, response, createAuthentication(new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID)));

        assertThat(savedTokenTenantIds).containsExactly(SECOND_TENANT_ID);
        assertThat(savedTokens.getFirst()
            .getUserId()).isEqualTo(Long.parseLong(SECOND_TENANT_ID));
        assertThat(getRememberMeCookieTenantId(response)).isEqualTo(SECOND_TENANT_ID);
    }

    @Test
    void testLoginSuccessIssuesTheTokenInTheTenantOfASocialUser() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        SocialOAuth2User socialOAuth2User = new SocialOAuth2User(
            new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID), Map.of());

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), response, createAuthentication(socialOAuth2User));

        assertThat(savedTokenTenantIds).containsExactly(SECOND_TENANT_ID);
        assertThat(getRememberMeCookieTenantId(response)).isEqualTo(SECOND_TENANT_ID);
    }

    @Test
    void testLoginSuccessUsesTheSessionTenantWhenThePrincipalCarriesNone() {
        MockHttpServletRequest request = createRememberMeRequest();

        HttpSession session = request.getSession();

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, SECOND_TENANT_ID);

        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(request, response, createAuthentication(createPlainUser()));

        assertThat(savedTokenTenantIds).containsExactly(SECOND_TENANT_ID);
        assertThat(getRememberMeCookieTenantId(response)).isEqualTo(SECOND_TENANT_ID);
    }

    @Test
    void testLoginSuccessUsesTheOnlyTenantOfTheLogin() {
        when(tenantService.getTenantIdsByUserLogin(LOGIN)).thenReturn(List.of(SECOND_TENANT_ID));

        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), response, createAuthentication(createPlainUser()));

        assertThat(savedTokenTenantIds).containsExactly(SECOND_TENANT_ID);
    }

    @Test
    void testLoginSuccessIssuesNoTokenWhenTheTenantIsAmbiguous() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), response, createAuthentication(createPlainUser()));

        verify(persistentTokenService, never()).save(any(PersistentToken.class));

        assertThat(getRememberMeCookies(response)).isEmpty();
    }

    @Test
    void testLoginSuccessInSingleTenantModeIssuesTheToken() {
        when(tenantService.isMultiTenantEnabled()).thenReturn(false);

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), new MockHttpServletResponse(), createAuthentication(createPlainUser()));

        assertThat(savedTokens).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testLoginSuccessSurvivesAFailureToSaveTheToken(boolean multiTenantEnabled) {
        when(tenantService.isMultiTenantEnabled()).thenReturn(multiTenantEnabled);

        doThrow(new DataAccessResourceFailureException("Connection lost")).when(persistentTokenService)
            .save(any(PersistentToken.class));

        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), response,
            createAuthentication(new TenantUser(LOGIN, "", List.of(), FIRST_TENANT_ID)));

        assertThat(getRememberMeCookies(response)).isEmpty();
    }

    @Test
    void testLoginFailAfterLoginSuccessDeletesTheIssuedTokenAndCancelsTheCookie() {
        MockHttpServletRequest request = createRememberMeRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        persistentTokenRememberMeServices.loginSuccess(
            request, response, createAuthentication(new TenantUser(LOGIN, "", List.of(), FIRST_TENANT_ID)));

        ArgumentCaptor<PersistentToken> persistentTokenArgumentCaptor = ArgumentCaptor.forClass(PersistentToken.class);

        verify(persistentTokenService).save(persistentTokenArgumentCaptor.capture());

        PersistentToken persistentToken = persistentTokenArgumentCaptor.getValue();

        persistentTokenRememberMeServices.loginFail(request, response);

        verify(persistentTokenService).delete(persistentToken.getSeries());

        assertThat(getRememberMeCookies(response).getLast()
            .getMaxAge()).isZero();
    }

    @Test
    void testLoginFailKeepsTheCookieOfASignedInPersonAfterAFailedSocialSignIn() {
        MockHttpServletRequest request = createRememberMeRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        HttpSession session = Objects.requireNonNull(request.getSession());

        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(createAuthentication(new TenantUser(LOGIN, "", List.of(), FIRST_TENANT_ID))));

        request.setRequestURI("/login/oauth2/code/google");

        persistentTokenRememberMeServices.loginFail(request, response);

        assertThat(getRememberMeCookies(response)).isEmpty();

        request.setRequestURI("/login/oauth2/code/sso-000001-1");

        persistentTokenRememberMeServices.loginFail(request, response);

        assertThat(getRememberMeCookies(response).getLast()
            .getMaxAge()).isZero();
    }

    @Test
    void testLoginFailCancelsTheCookieWhenNobodyIsSignedIn() {
        MockHttpServletRequest request = createRememberMeRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        request.setRequestURI("/login/oauth2/code/google");

        persistentTokenRememberMeServices.loginFail(request, response);

        assertThat(getRememberMeCookies(response).getLast()
            .getMaxAge()).isZero();
    }

    @Test
    void testLoginSuccessOfTwoFactorUserIssuesTheTokenOnlyAfterTheCodeIsVerified() {
        mockTwoFactorUser(true);

        MockHttpServletRequest loginRequest = createRememberMeRequest();
        MockHttpServletResponse loginResponse = new MockHttpServletResponse();
        Authentication authentication = createAuthentication(
            new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID));

        persistentTokenRememberMeServices.loginSuccess(loginRequest, loginResponse, authentication);

        assertThat(savedTokens).isEmpty();
        assertThat(getRememberMeCookies(loginResponse)).isEmpty();

        MockHttpServletResponse verifyResponse = new MockHttpServletResponse();

        persistentTokenRememberMeServices.onTwoFactorSuccess(
            createVerifyRequest(loginRequest), verifyResponse, authentication);

        assertThat(savedTokenTenantIds).containsExactly(SECOND_TENANT_ID);
        assertThat(savedTokens.getFirst()
            .isTwoFactorVerified()).isTrue();
        assertThat(getRememberMeCookieTenantId(verifyResponse)).isEqualTo(SECOND_TENANT_ID);

        persistentTokenRememberMeServices.onTwoFactorSuccess(
            createVerifyRequest(loginRequest), new MockHttpServletResponse(), authentication);

        assertThat(savedTokens).hasSize(1);
    }

    @Test
    void testLoginSuccessDefersTheTokenWhenTheCachedUserIsStale() {
        mockTwoFactorUser(true);

        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(
            invocation -> Optional.of(createUser(TenantContext.getCurrentTenantId())));

        MockHttpServletRequest loginRequest = createRememberMeRequest();
        Authentication authentication = createAuthentication(
            new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID));

        persistentTokenRememberMeServices.loginSuccess(loginRequest, new MockHttpServletResponse(), authentication);

        assertThat(savedTokens).isEmpty();

        persistentTokenRememberMeServices.onTwoFactorSuccess(
            createVerifyRequest(loginRequest), new MockHttpServletResponse(), authentication);

        assertThat(savedTokens).hasSize(1);
        assertThat(savedTokens.getFirst()
            .isTwoFactorVerified()).isTrue();
    }

    @Test
    void testLoginWithoutRememberMeDropsTheChoiceOfAnEarlierLogin() {
        mockTwoFactorUser(true);

        MockHttpServletRequest rememberMeRequest = createRememberMeRequest();
        Authentication authentication = createAuthentication(
            new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID));

        persistentTokenRememberMeServices.loginSuccess(
            rememberMeRequest, new MockHttpServletResponse(), authentication);

        MockHttpServletRequest plainRequest = new MockHttpServletRequest("POST", "/api/authentication");

        plainRequest.setSession(rememberMeRequest.getSession());

        persistentTokenRememberMeServices.loginSuccess(plainRequest, new MockHttpServletResponse(), authentication);
        persistentTokenRememberMeServices.onTwoFactorSuccess(
            createVerifyRequest(plainRequest), new MockHttpServletResponse(), authentication);

        assertThat(savedTokens).isEmpty();
    }

    @Test
    void testLoginSuccessIssuesTheTokenWhenTwoFactorAuthenticationIsDisabledOnTheServer() {
        mockTwoFactorUser(false);

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), new MockHttpServletResponse(),
            createAuthentication(new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID)));

        assertThat(savedTokens).hasSize(1);
    }

    @Test
    void testLoginSuccessIssuesTheTokenOfAUserWithoutTwoFactorAuthentication() {
        when(twoFactorAuthenticationCustomizerProvider.getIfAvailable()).thenReturn(authentication -> true);

        persistentTokenRememberMeServices.loginSuccess(
            createRememberMeRequest(), new MockHttpServletResponse(),
            createAuthentication(new TenantUser(LOGIN, "", List.of(), SECOND_TENANT_ID)));

        assertThat(savedTokens).hasSize(1);
        assertThat(savedTokens.getFirst()
            .isTwoFactorVerified()).isFalse();
    }

    @Test
    void testAutoLoginIsRefusedWhenTheTokenIsRemovedDuringTheRefresh() {
        mockStoredToken();

        when(persistentTokenService.refresh(any(PersistentToken.class))).thenReturn(false);

        MockHttpServletRequest request = createAutoLoginRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, request, response))
                .isInstanceOf(RememberMeAuthenticationException.class);

        assertThat(getRememberMeCookies(response)).isEmpty();
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testAutoLoginRefreshDoesNotSaveTheWholeToken() {
        mockStoredToken();

        autoLogin();

        verify(persistentTokenService).refresh(any(PersistentToken.class));
        verify(persistentTokenService, never()).save(any(PersistentToken.class));
    }

    @Test
    void testAutoLoginOfADeactivatedUserIsRefusedAndRemovesTheToken() {
        mockStoredToken();

        User deactivatedUser = createUser(FIRST_TENANT_ID);

        deactivatedUser.setActivated(false);

        when(userService.getUser(anyLong())).thenReturn(deactivatedUser);

        assertThatThrownBy(() -> autoLogin())
            .isInstanceOf(RememberMeAuthenticationException.class);

        verify(persistentTokenService).delete(SERIES);

        assertThat(savedTokens).isEmpty();
    }

    @Test
    void testAutoLoginWithinTheUpgradeWindowRefusesAUserDeactivatedMeanwhile() {
        mockStoredToken();

        autoLogin();

        when(((LoginUserDetailsLoader) userDetailsService).loadUserByLogin(FIRST_TENANT_ID, LOGIN))
            .thenThrow(new UserNotActivatedException("not activated"));

        assertThatThrownBy(() -> autoLogin())
            .isInstanceOf(RememberMeAuthenticationException.class);
    }

    @Test
    void testAutoLoginOfATwoFactorUserRefusesATokenIssuedWithoutTheCode() {
        mockStoredToken();
        mockTwoFactorUser(true);

        assertThatThrownBy(() -> autoLogin())
            .isInstanceOf(RememberMeAuthenticationException.class);

        verify(persistentTokenService).delete(SERIES);

        assertThat(savedTokens).isEmpty();
    }

    @Test
    void testAutoLoginOfATwoFactorUserAcceptsATokenIssuedAfterTheCode() {
        PersistentToken persistentToken = mockStoredToken();

        persistentToken.setTwoFactorVerified(true);

        mockTwoFactorUser(true);

        UserDetails userDetails = autoLogin();

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        assertThat(savedTokens.getFirst()
            .isTwoFactorVerified()).isTrue();
    }

    @Test
    void testAutoLoginOfATwoFactorUserIsAcceptedWhenTwoFactorAuthenticationIsDisabledOnTheServer() {
        mockStoredToken();
        mockTwoFactorUser(false);

        UserDetails userDetails = autoLogin();

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
    }

    @Test
    void testLoginFailWithoutIssuedTokenDeletesNothing() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/authentication");

        persistentTokenRememberMeServices.loginFail(request, new MockHttpServletResponse());

        verify(persistentTokenService, never()).delete(anyString());
    }

    @Test
    void testNotRegisteredWhenLoginDisabled() {
        new ApplicationContextRunner()
            .withPropertyValues("bytechef.security.login.enabled=false")
            .withUserConfiguration(PersistentTokenRememberMeServices.class)
            .run(context -> assertThat(context)
                .hasNotFailed()
                .doesNotHaveBean(PersistentTokenRememberMeServices.class));
    }

    @Test
    void testRegisteredByDefault() {
        new ApplicationContextRunner()
            .withBean(RememberMeKey.class, () -> {
                RememberMeKey rememberMeKey = mock(RememberMeKey.class);

                when(rememberMeKey.getKey()).thenReturn("remember-me-test-key");

                return rememberMeKey;
            })
            .withBean(UserDetailsService.class, () -> mock(UserDetailsService.class))
            .withBean(PersistentTokenService.class, () -> persistentTokenService)
            .withBean(TenantService.class, () -> tenantService)
            .withUserConfiguration(PersistentTokenRememberMeServices.class)
            .run(context -> assertThat(context).hasSingleBean(PersistentTokenRememberMeServices.class));
    }

    private static MockHttpServletRequest createVerifyRequest(MockHttpServletRequest loginRequest) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/mfa/verify");

        request.setSession(loginRequest.getSession());

        return request;
    }

    private void mockTwoFactorUser(boolean twoFactorAuthenticationEnabled) {
        if (twoFactorAuthenticationEnabled) {
            when(twoFactorAuthenticationCustomizerProvider.getIfAvailable()).thenReturn(authentication -> true);
        }

        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(invocation -> {
            User user = createUser(TenantContext.getCurrentTenantId());

            user.setTotpEnabled(true);

            return Optional.of(user);
        });
        when(userService.fetchUser(anyLong())).thenAnswer(invocation -> {
            User user = createUser(TenantContext.getCurrentTenantId());

            user.setTotpEnabled(true);

            return Optional.of(user);
        });
        when(userService.getUser(anyLong())).thenAnswer(invocation -> {
            User user = createUser(TenantContext.getCurrentTenantId());

            user.setTotpEnabled(true);

            return user;
        });
    }

    private UserDetails autoLogin() {
        return persistentTokenRememberMeServices.processAutoLoginCookie(
            new String[] {
                SERIES, TOKEN_VALUE, FIRST_TENANT_ID
            }, createAutoLoginRequest(), new MockHttpServletResponse());
    }

    private PersistentToken mockStoredToken() {
        PersistentToken persistentToken = new PersistentToken();

        persistentToken.setSeries(SERIES);
        persistentToken.setTokenDate(LocalDate.now());
        persistentToken.setTokenValue(TOKEN_VALUE);
        persistentToken.setUser(createUser(FIRST_TENANT_ID));

        when(persistentTokenService.fetchPersistentToken(SERIES)).thenAnswer(invocation -> {
            String currentTenantId = TenantContext.getCurrentTenantId();

            return currentTenantId.equals(FIRST_TENANT_ID) ? Optional.of(persistentToken) : Optional.empty();
        });
        when(userService.getUser(anyLong())).thenAnswer(
            invocation -> createUser(TenantContext.getCurrentTenantId()));
        when(((LoginUserDetailsLoader) userDetailsService).loadUserByLogin(FIRST_TENANT_ID, LOGIN))
            .thenReturn(createPlainUser());

        return persistentToken;
    }

    private static MockHttpServletRequest createAutoLoginRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/account");

        request.addHeader("User-Agent", "Test agent");

        return request;
    }

    private static Authentication createAuthentication(UserDetails userDetails) {
        return UsernamePasswordAuthenticationToken.authenticated(userDetails, null, List.of());
    }

    private static UserDetails createPlainUser() {
        return new org.springframework.security.core.userdetails.User(LOGIN, "", List.of());
    }

    private static MockHttpServletRequest createRememberMeRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/authentication");

        request.setParameter(AbstractRememberMeServices.DEFAULT_PARAMETER, "true");
        request.addHeader("User-Agent", "Test agent");

        return request;
    }

    private static User createUser(String tenantId) {
        User user = new User();

        user.setActivated(true);
        user.setId(TenantContext.DEFAULT_TENANT_ID.equals(tenantId) ? 1L : Long.parseLong(tenantId));
        user.setLogin(LOGIN);

        return user;
    }

    private static List<Cookie> getRememberMeCookies(MockHttpServletResponse response) {
        return Arrays.stream(response.getCookies())
            .filter(cookie -> AbstractRememberMeServices.SPRING_SECURITY_REMEMBER_ME_COOKIE_KEY.equals(
                cookie.getName()))
            .toList();
    }

    private static String getRememberMeCookieTenantId(MockHttpServletResponse response) {
        Cookie cookie = getRememberMeCookies(response).getLast();

        String decodedValue = EncodingUtils.base64DecodeToString(cookie.getValue());

        String[] cookieTokens = decodedValue.split(":");

        return cookieTokens[2];
    }
}
