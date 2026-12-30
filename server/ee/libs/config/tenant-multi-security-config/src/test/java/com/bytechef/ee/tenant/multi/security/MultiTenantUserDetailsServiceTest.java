/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class MultiTenantUserDetailsServiceTest {

    private static final String EMAIL = "jane@example.com";
    private static final String LOGIN = "jane";
    private static final String TENANT_ID = "000003";

    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);
    private MultiTenantUserDetailsService multiTenantUserDetailsService;

    @BeforeEach
    void beforeEach() {
        multiTenantUserDetailsService = new MultiTenantUserDetailsService(mock(AuthorityService.class), tenantService);

        ApplicationContext applicationContext = mock(ApplicationContext.class);

        when(applicationContext.getBean(UserService.class)).thenReturn(userService);

        multiTenantUserDetailsService.setApplicationContext(applicationContext);

        when(userService.isUserActivated(LOGIN)).thenAnswer(
            invocation -> TENANT_ID.equals(TenantContext.getCurrentTenantId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EMAIL, LOGIN
    })
    void testDeactivatedUserIsRefusedWhenTheLoadedUserIsOutdated(String name) {
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(tenantService.getTenantIdsByUserLogin(LOGIN)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> createUser());
        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(invocation -> createUser());
        when(userService.isUserActivated(LOGIN)).thenReturn(false);

        assertThatThrownBy(() -> multiTenantUserDetailsService.loadUserByUsername(name))
            .isInstanceOf(UserNotActivatedException.class);
    }

    @Test
    void testLoadUserByLoginRecordsTheTenantTheUserWasLoadedFrom() {
        when(tenantService.getTenantIdsByUserLogin(LOGIN)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(invocation -> createUser());

        UserDetails userDetails = multiTenantUserDetailsService.loadUserByUsername(LOGIN);

        assertThat(userDetails).isInstanceOf(TenantUser.class);
        assertThat(((TenantUser) userDetails).getTenantId()).isEqualTo(TENANT_ID);
        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
    }

    @Test
    void testLoadUserByLoginIgnoresTheCase() {
        when(tenantService.getTenantIdsByUserLogin("JANE")).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(invocation -> createUser());

        UserDetails userDetails = multiTenantUserDetailsService.loadUserByUsername("JANE");

        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
    }

    @Test
    void testLoadUserByLoginWithADottedCapitalI() {
        String typedLogin = "\u0130brahim";
        String storedLogin = "i\u0307brahim";

        User user = new User();

        user.setActivated(true);
        user.setLogin(storedLogin);
        user.setPassword(String.valueOf(UUID.randomUUID()));

        when(tenantService.getTenantIdsByUserLogin(typedLogin)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(storedLogin)).thenReturn(Optional.of(user));
        when(userService.isUserActivated(storedLogin)).thenReturn(true);

        UserDetails userDetails = multiTenantUserDetailsService.loadUserByUsername(typedLogin);

        assertThat(userDetails.getUsername()).isEqualTo(storedLogin);
    }

    @Test
    void testLoadUserByLookAlikeLoginIsRejected() {
        String lookAlikeLogin = "\u212Aelvin";

        User user = new User();

        user.setActivated(true);
        user.setLogin("kelvin");
        user.setPassword(String.valueOf(UUID.randomUUID()));

        when(tenantService.getTenantIdsByUserLogin(anyString())).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin("kelvin")).thenReturn(Optional.of(user));
        when(userService.isUserActivated("kelvin")).thenReturn(true);

        assertThatThrownBy(() -> multiTenantUserDetailsService.loadUserByUsername(lookAlikeLogin))
            .isInstanceOf(UsernameNotFoundException.class);

        verify(tenantService).getTenantIdsByUserLogin(lookAlikeLogin);
    }

    @Test
    void testLoadUserByLoginReadsTheUserOnlyInTheGivenTenant() {
        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(
            invocation -> TENANT_ID.equals(TenantContext.getCurrentTenantId()) ? createUser() : Optional.empty());

        UserDetails userDetails = multiTenantUserDetailsService.loadUserByLogin(TENANT_ID, LOGIN);

        assertThat(((TenantUser) userDetails).getTenantId()).isEqualTo(TENANT_ID);
        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
        assertThatThrownBy(() -> multiTenantUserDetailsService.loadUserByLogin("000004", LOGIN))
            .isInstanceOf(UsernameNotFoundException.class);

        verifyNoInteractions(tenantService);
    }

    @Test
    void testLoadUserByEmailRecordsTheTenantTheUserWasLoadedFrom() {
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> createUser());

        UserDetails userDetails = multiTenantUserDetailsService.loadUserByUsername(EMAIL);

        assertThat(userDetails).isInstanceOf(TenantUser.class);
        assertThat(((TenantUser) userDetails).getTenantId()).isEqualTo(TENANT_ID);
        assertThat(userDetails.getUsername()).isEqualTo(LOGIN);
    }

    @Test
    void testLoadUserByEmailMatchingSeveralTenantsIsRejected() {
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID, "000004"));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> createUser());

        assertThatThrownBy(() -> multiTenantUserDetailsService.loadUserByUsername(EMAIL))
            .isInstanceOf(UsernameNotFoundException.class);

        verify(userService, never()).fetchUserByEmail(anyString());
    }

    @Test
    void testLoadUserByLoginMatchingSeveralTenantsIsRejected() {
        when(tenantService.getTenantIdsByUserLogin(LOGIN)).thenReturn(List.of(TENANT_ID, "000004"));
        when(userService.fetchUserByLogin(LOGIN)).thenAnswer(invocation -> createUser());

        assertThatThrownBy(() -> multiTenantUserDetailsService.loadUserByUsername(LOGIN))
            .isInstanceOf(UsernameNotFoundException.class);

        verify(userService, never()).fetchUserByLogin(anyString());
    }

    private static Optional<User> createUser() {
        if (!TENANT_ID.equals(TenantContext.getCurrentTenantId())) {
            return Optional.empty();
        }

        User user = new User();

        user.setActivated(true);
        user.setLogin(LOGIN);
        user.setPassword(String.valueOf(UUID.randomUUID()));

        return Optional.of(user);
    }
}
