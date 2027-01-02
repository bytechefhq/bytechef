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

package com.bytechef.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * @author Ivica Cardic
 */
class AccountAuthenticationProviderTest {

    private static final String LOGIN = "jane";

    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final UserDetailsService userDetailsService = mock(UserDetailsService.class);
    private final UserService userService = mock(UserService.class);

    private AccountAuthenticationProvider accountAuthenticationProvider;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void beforeEach() {
        ObjectProvider<UserService> userServiceProvider = mock(ObjectProvider.class);

        when(userServiceProvider.getObject()).thenReturn(userService);
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(passwordEncoder.matches("correct", "encoded")).thenReturn(true);
        when(userDetailsService.loadUserByUsername(LOGIN)).thenReturn(createUserDetails());

        accountAuthenticationProvider = new AccountAuthenticationProvider(
            passwordEncoder, userDetailsService, userServiceProvider);
    }

    @Test
    void testCorrectPasswordResetsTheAttempts() {
        when(userService.registerPasswordAttempt(LOGIN)).thenReturn(true);

        assertThat(accountAuthenticationProvider.authenticate(createToken("correct"))).isNotNull();

        verify(userService).resetPasswordAttempts(LOGIN);
    }

    @Test
    void testWrongPasswordIsReportedAsBadCredentials() {
        when(userService.registerPasswordAttempt(LOGIN)).thenReturn(true);

        assertThatThrownBy(() -> accountAuthenticationProvider.authenticate(createToken("wrong")))
            .isInstanceOf(BadCredentialsException.class);

        verify(userService, never()).resetPasswordAttempts(anyString());
    }

    @Test
    void testCorrectPasswordOfALockedAccountIsCheckedAndRefused() {
        when(userService.isPasswordLocked(LOGIN)).thenReturn(true);

        assertThatThrownBy(() -> accountAuthenticationProvider.authenticate(createToken("correct")))
            .isInstanceOf(LockedException.class);

        verify(passwordEncoder).matches("correct", "encoded");
        verify(userService, never()).resetPasswordAttempts(anyString());
    }

    @Test
    void testRefusedAttemptNeverSignsInWhenTheLockExpiresMeanwhile() {
        assertThatThrownBy(() -> accountAuthenticationProvider.authenticate(createToken("correct")))
            .isInstanceOf(LockedException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "000042")
    void testFailureToCountAnAttemptIsAnAuthenticationFailure(String tenantId) {
        when(userDetailsService.loadUserByUsername(LOGIN)).thenReturn(
            tenantId == null ? createUserDetails() : new TenantUser(LOGIN, "encoded", List.of(), tenantId));
        when(userService.registerPasswordAttempt(LOGIN)).thenThrow(new QueryTimeoutException("timeout"));

        assertThatThrownBy(() -> accountAuthenticationProvider.authenticate(createToken("correct")))
            .isInstanceOf(InternalAuthenticationServiceException.class)
            .hasRootCauseInstanceOf(QueryTimeoutException.class);
    }

    @Test
    void testUnknownLoginStillChecksAPassword() {
        when(userDetailsService.loadUserByUsername("unknown")).thenThrow(new UsernameNotFoundException("unknown"));

        assertThatThrownBy(
            () -> accountAuthenticationProvider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("unknown", "correct")))
                    .isInstanceOf(BadCredentialsException.class);

        verify(passwordEncoder).matches(any(), any());
        verifyNoInteractions(userService);
    }

    @Test
    void testMissingPasswordIsNotCounted() {
        assertThatThrownBy(() -> accountAuthenticationProvider.authenticate(createToken(null)))
            .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(userService);
    }

    @Test
    void testAttemptIsCountedInTheTenantOfTheUser() {
        when(userDetailsService.loadUserByUsername(LOGIN)).thenReturn(
            new TenantUser(LOGIN, "encoded", List.of(), "000042"));
        when(userService.registerPasswordAttempt(LOGIN)).thenAnswer(
            invocation -> "000042".equals(TenantContext.getCurrentTenantId()));

        assertThat(accountAuthenticationProvider.authenticate(createToken("correct"))).isNotNull();
        assertThat(TenantContext.getCurrentTenantId()).isNotEqualTo("000042");
    }

    private static UsernamePasswordAuthenticationToken createToken(String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(LOGIN, password);
    }

    private static UserDetails createUserDetails() {
        return new User(LOGIN, "encoded", List.of());
    }
}
