/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.service.TenantService;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SsoTenantUserResolverTest {

    private static final String EMAIL = "someone@example.com";
    private static final String LOGIN = "kelvin";
    private static final String TENANT_ID = "000003";

    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);

    private final SsoTenantUserResolver ssoTenantUserResolver = new SsoTenantUserResolver(
        mock(AuthorityService.class), tenantService, userService);

    @BeforeEach
    void beforeEach() {
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(userService.fetchUserByEmail(EMAIL)).thenReturn(Optional.of(createUser(LOGIN, EMAIL)));
    }

    @Test
    void testUserIsResolvedInTheTenantOfItsEmail() {
        assertThat(ssoTenantUserResolver.resolveTenantUser(createUser(LOGIN, EMAIL)))
            .map(TenantUser::getTenantId)
            .contains(TENANT_ID);
    }

    @Test
    void testUserWithoutAnEmailIsNotResolvedByItsLogin() {
        when(tenantService.getTenantIdsByUserLogin(anyString())).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.of(createUser(LOGIN, EMAIL)));

        assertThat(ssoTenantUserResolver.resolveTenantUser(createUser(LOGIN, null))).isEmpty();
    }

    private static User createUser(String login, @Nullable String email) {
        User user = new User();

        user.setActivated(true);
        user.setEmail(email);
        user.setLogin(login);

        return user;
    }
}
