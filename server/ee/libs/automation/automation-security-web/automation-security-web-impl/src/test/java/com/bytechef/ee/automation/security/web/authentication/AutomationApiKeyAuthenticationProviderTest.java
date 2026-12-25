/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AutomationApiKeyAuthenticationProviderTest {

    private static final String SECRET_KEY = "secret-key-value";

    private static final long WORKSPACE_ID = 3L;

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);
    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final WorkspaceApiKeyService workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

    @Test
    void testUnknownSecretKeyIsRejectedAsBadCredentials() {
        assertThatThrownBy(
            () -> newProvider(true, true).authenticate(new AutomationApiKeyAuthenticationToken(0, "unknown", "public")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Unknown API secret key");
    }

    @Test
    void testAuthenticatedTokenCarriesTheApiKeyId() {
        Authentication authentication = newProvider(true, true).authenticate(newToken());

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(((AutomationApiKeyAuthenticationToken) authentication).getApiKeyId()).isEqualTo(7L);

        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticatedTokenIsBoundToTheKeyWorkspaceAndEnvironment() {
        AutomationApiKeyAuthenticationToken authentication =
            (AutomationApiKeyAuthenticationToken) newProvider(true, true).authenticate(newToken());

        assertThat(authentication.fetchApiKeyBoundPrincipal())
            .contains(new ApiKeyBoundPrincipal(Environment.STAGING, WORKSPACE_ID));
        assertThat(ApiKeyBoundPrincipal.fetch(authentication))
            .contains(new ApiKeyBoundPrincipal(Environment.STAGING, WORKSPACE_ID));
    }

    @Test
    void testOwnerAdminAuthorityIsDropped() {
        AutomationApiKeyAuthenticationProvider provider = newProvider(true, true);

        Authority adminAuthority = mock(Authority.class);
        Authority userAuthority = mock(Authority.class);

        when(adminAuthority.getName()).thenReturn(AuthorityConstants.ADMIN);
        when(userAuthority.getName()).thenReturn(AuthorityConstants.USER);
        when(authorityService.fetchAuthority(1L)).thenReturn(Optional.of(adminAuthority));
        when(authorityService.fetchAuthority(2L)).thenReturn(Optional.of(userAuthority));

        Authentication authentication = provider.authenticate(newToken());

        assertThat(authentication.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly(AuthorityConstants.USER);
    }

    @Test
    void testApiKeyWithoutAWorkspaceIsRejected() {
        AutomationApiKeyAuthenticationProvider provider = newProvider(true, true);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> provider.authenticate(newToken()))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid API key");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testApiKeyOfAFormerWorkspaceMemberIsRejected() {
        AutomationApiKeyAuthenticationProvider provider = newProvider(true, true);

        when(permissionService.isCurrentUserWorkspaceMember(WORKSPACE_ID)).thenReturn(false);

        assertThatThrownBy(() -> provider.authenticate(newToken()))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid API key");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAdminApiKeyIsRejected() {
        assertThatThrownBy(() -> newProvider(null, true, true).authenticate(newToken()))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Automation API key required");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testEmbeddedApiKeyIsRejected() {
        assertThatThrownBy(() -> newProvider(PlatformType.EMBEDDED, true, true).authenticate(newToken()))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Automation API key required");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testInactiveUserIsRejectedWithoutTheSecretKeyInTheMessage() {
        assertThatThrownBy(() -> newProvider(false, true).authenticate(newToken()))
            .isInstanceOf(UserNotActivatedException.class)
            .hasMessage("User admin@localhost.com was not activated");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testMissingUserIsRejectedWithoutTheSecretKeyInTheMessage() {
        assertThatThrownBy(() -> newProvider(true, false).authenticate(newToken()))
            .isInstanceOf(UsernameNotFoundException.class)
            .hasMessage("User 1 was not found in the database");

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    private static AutomationApiKeyAuthenticationToken newToken() {
        return new AutomationApiKeyAuthenticationToken(0, SECRET_KEY, "public");
    }

    private AutomationApiKeyAuthenticationProvider newProvider(boolean activated, boolean userExists) {
        return newProvider(PlatformType.AUTOMATION, activated, userExists);
    }

    private AutomationApiKeyAuthenticationProvider newProvider(
        PlatformType type, boolean activated, boolean userExists) {

        ApiKey apiKey = mock(ApiKey.class);

        when(apiKey.getType()).thenReturn(PlatformType.AUTOMATION);

        when(apiKey.getId()).thenReturn(7L);
        when(apiKey.getEnvironment()).thenReturn(Environment.STAGING);
        when(apiKey.getType()).thenReturn(type);
        when(apiKey.getUserId()).thenReturn(1L);

        when(apiKeyService.fetchApiKey(SECRET_KEY, 0L)).thenReturn(Optional.of(apiKey));

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(activated);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getPassword()).thenReturn("password");
        when(user.getAuthorityIds()).thenReturn(List.of(1L, 2L));

        UserService userService = mock(UserService.class);

        when(userService.fetchUser(anyLong())).thenReturn(userExists ? Optional.of(user) : Optional.empty());

        Authority userAuthority = mock(Authority.class);

        when(userAuthority.getName()).thenReturn(AuthorityConstants.USER);
        when(authorityService.fetchAuthority(anyLong())).thenReturn(Optional.of(userAuthority));

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(WORKSPACE_ID));
        when(permissionService.isCurrentUserWorkspaceMember(WORKSPACE_ID)).thenReturn(true);

        return new AutomationApiKeyAuthenticationProvider(
            apiKeyService, authorityService, permissionService, userService, workspaceApiKeyService);
    }

    @Nested
    @SuppressFBWarnings("HARD_CODE_PASSWORD")
    class PlatformTypeEnforcement {

        private static final long ENVIRONMENT_ID = 1L;
        private static final String TYPED_SECRET_KEY = "secret-key";
        private static final long USER_ID = 7L;

        private ApiKeyService apiKeyService;
        private AutomationApiKeyAuthenticationProvider automationApiKeyAuthenticationProvider;
        private PermissionService permissionService;
        private UserService userService;
        private WorkspaceApiKeyService workspaceApiKeyService;

        @BeforeEach
        void setUp() {
            apiKeyService = mock(ApiKeyService.class);
            permissionService = mock(PermissionService.class);
            userService = mock(UserService.class);
            workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

            automationApiKeyAuthenticationProvider =
                new AutomationApiKeyAuthenticationProvider(
                    apiKeyService, mock(AuthorityService.class), permissionService, userService,
                    workspaceApiKeyService);
        }

        @Test
        void testRejectsAPlatformKey() {
            when(apiKeyService.fetchApiKey(TYPED_SECRET_KEY, ENVIRONMENT_ID))
                .thenReturn(Optional.of(createApiKey(null)));

            assertThatThrownBy(() -> automationApiKeyAuthenticationProvider
                .authenticate(new AutomationApiKeyAuthenticationToken(ENVIRONMENT_ID, TYPED_SECRET_KEY, "tenant")))
                    .isInstanceOf(BadCredentialsException.class);

            verify(userService, never()).fetchUser(anyLong());
        }

        @Test
        void testRejectsAnEmbeddedKey() {
            when(apiKeyService.fetchApiKey(TYPED_SECRET_KEY, ENVIRONMENT_ID))
                .thenReturn(Optional.of(createApiKey(PlatformType.EMBEDDED)));

            assertThatThrownBy(() -> automationApiKeyAuthenticationProvider
                .authenticate(new AutomationApiKeyAuthenticationToken(ENVIRONMENT_ID, TYPED_SECRET_KEY, "tenant")))
                    .isInstanceOf(BadCredentialsException.class);

            verify(userService, never()).fetchUser(anyLong());
        }

        @Test
        void testAcceptsAnAutomationKey() {
            User user = mock(User.class);

            when(user.getAuthorityIds()).thenReturn(List.of());
            when(user.getLogin()).thenReturn("login");
            when(user.getPassword()).thenReturn("password");
            when(user.isActivated()).thenReturn(true);
            when(apiKeyService.fetchApiKey(TYPED_SECRET_KEY, ENVIRONMENT_ID))
                .thenReturn(Optional.of(createApiKey(PlatformType.AUTOMATION)));
            when(permissionService.isCurrentUserWorkspaceMember(WORKSPACE_ID)).thenReturn(true);
            when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(user));
            when(workspaceApiKeyService.fetchApiKeyWorkspaceId(1L)).thenReturn(Optional.of(WORKSPACE_ID));

            Authentication authentication = automationApiKeyAuthenticationProvider.authenticate(
                new AutomationApiKeyAuthenticationToken(ENVIRONMENT_ID, TYPED_SECRET_KEY, "tenant"));

            assertThat(authentication.getName()).isEqualTo("login");
        }

        private static ApiKey createApiKey(PlatformType type) {
            ApiKey apiKey = new ApiKey();

            apiKey.setEnvironment(Environment.STAGING);
            apiKey.setId(1L);
            apiKey.setName("key");
            apiKey.setSecretKey(TYPED_SECRET_KEY);
            apiKey.setType(type);
            apiKey.setUserId(USER_ID);

            return apiKey;
        }
    }
}
