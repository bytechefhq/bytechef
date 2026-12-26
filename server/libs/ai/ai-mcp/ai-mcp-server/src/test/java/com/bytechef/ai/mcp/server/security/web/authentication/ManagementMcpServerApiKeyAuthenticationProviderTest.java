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

package com.bytechef.ai.mcp.server.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.security.web.TestMcpApiKeyWorkspaceResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyImpl;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("HARD_CODE_PASSWORD")
class ManagementMcpServerApiKeyAuthenticationProviderTest {

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);
    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final PropertyService propertyService = mock(PropertyService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkspaceApiKeyService workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

    private final ManagementMcpServerApiKeyAuthenticationProvider managementMcpServerApiKeyAuthenticationProvider =
        new ManagementMcpServerApiKeyAuthenticationProvider(
            apiKeyService, authorityService, propertyService, userService,
            new TestMcpApiKeyWorkspaceResolver(permissionService, workspaceApiKeyService));

    @BeforeEach
    void beforeEach() {
        Property property = mock(Property.class);

        when(property.get("secretKey")).thenReturn("server-secret");
        when(propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null))
            .thenReturn(Optional.of(property));
    }

    @Test
    void testAuthenticateWithValidAdminApiKeySucceeds() {
        mockApiKey(null, null);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.PRODUCTION, "server-secret"));

        assertThat(authentication.isAuthenticated()).isTrue();
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticateWithEmbeddedApiKeySucceedsWithItsEnvironmentAndNoWorkspace() {
        mockApiKey(PlatformType.EMBEDDED, Environment.STAGING);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.DEVELOPMENT, null, null));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(ApiKeyBoundPrincipal.fetch(authentication)).isEmpty();
        assertThat(((McpApiKeyEntity) authentication.getPrincipal()).fetchApiKeyEnvironment())
            .contains(Environment.STAGING);
        verify(workspaceApiKeyService, never()).fetchApiKeyWorkspaceId(anyLong());
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticateWithEmbeddedApiKeyOfAnotherEnvironmentFails() {
        mockApiKey(PlatformType.EMBEDDED, Environment.DEVELOPMENT);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, Environment.PRODUCTION, null)));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithAutomationApiKeyOfAWorkspaceMemberSucceedsAndBindsTheWorkspace() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(3L));
        when(permissionService.isCurrentUserWorkspaceMember(3L)).thenReturn(true);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.PRODUCTION, Environment.PRODUCTION, null));

        assertThat(authentication.isAuthenticated()).isTrue();

        ApiKeyBoundPrincipal apiKeyBoundPrincipal = ApiKeyBoundPrincipal.fetch(authentication)
            .orElseThrow();

        assertThat(apiKeyBoundPrincipal.workspaceId()).isEqualTo(3L);
        assertThat(apiKeyBoundPrincipal.environment()).isEqualTo(Environment.PRODUCTION);
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticateWithAutomationApiKeyWithoutEnvironmentHeaderSucceeds() {
        mockApiKey(PlatformType.AUTOMATION, Environment.STAGING);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(3L));
        when(permissionService.isCurrentUserWorkspaceMember(3L)).thenReturn(true);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.DEVELOPMENT, null, null));

        assertThat(authentication.isAuthenticated()).isTrue();
    }

    @Test
    void testAuthenticateWithAutomationApiKeyOfAnotherEnvironmentFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(3L));
        when(permissionService.isCurrentUserWorkspaceMember(3L)).thenReturn(true);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, Environment.PRODUCTION, null)));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithAutomationApiKeyWithoutWorkspaceFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, null)));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithAutomationApiKeyOfAFormerWorkspaceMemberFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(3L));
        when(permissionService.isCurrentUserWorkspaceMember(3L)).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, null)));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithAdminApiKeyIsNotBoundToAWorkspace() {
        mockApiKey(null, null);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.STAGING, Environment.STAGING, "server-secret"));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(ApiKeyBoundPrincipal.fetch(authentication)).isEmpty();

        McpApiKeyEntity mcpApiKeyEntity = (McpApiKeyEntity) Objects.requireNonNull(authentication.getPrincipal());

        assertThat(mcpApiKeyEntity.getEnvironment()).isEqualTo(Environment.STAGING);
        verify(workspaceApiKeyService, never()).fetchApiKeyWorkspaceId(anyLong());
    }

    @Test
    void testAuthenticateWithAdminApiKeyWithoutEnvironmentHeaderHasNoEnvironment() {
        mockApiKey(null, null);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.DEVELOPMENT, null, "server-secret"));

        McpApiKeyEntity mcpApiKeyEntity = (McpApiKeyEntity) Objects.requireNonNull(authentication.getPrincipal());

        assertThat(mcpApiKeyEntity.getEnvironment()).isNull();
    }

    @Test
    void testAuthenticateWithAutomationApiKeyOfATenantAdminDropsTheAdminAuthority() {
        mockApiKey(PlatformType.AUTOMATION, Environment.DEVELOPMENT, List.of(1L));

        Authority authority = mock(Authority.class);

        when(authority.getName()).thenReturn(AuthorityConstants.ADMIN);
        when(authorityService.fetchAuthority(1L)).thenReturn(Optional.of(authority));
        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(3L));
        when(permissionService.isCurrentUserWorkspaceMember(3L)).thenReturn(true);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.DEVELOPMENT, null, null));

        assertThat(authentication.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .doesNotContain(AuthorityConstants.ADMIN);
    }

    @Test
    void testAuthenticateWithWrongMcpServerSecretKeyFails() {
        mockApiKey(null, null);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, "wrong-server-secret")));
    }

    @Test
    void testAuthenticateAcceptsAnAdminApiKeyInAnyEnvironment() {
        mockApiKey(null, null);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.STAGING, "server-secret"));

        assertThat(authentication.isAuthenticated()).isTrue();
    }

    @Test
    void testAuthenticateWithLegacyAuthenticationRequiredFalseStillRequiresAValidApiKey() {
        Property property = mock(Property.class);

        when(property.get("secretKey")).thenReturn("server-secret");
        when(property.get("authenticationRequired")).thenReturn(false);
        when(propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null))
            .thenReturn(Optional.of(property));

        when(apiKeyService.fetchApiKey("api-secret")).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, "server-secret")));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithMissingMcpServerPropertyFails() {
        when(propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null)).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.PRODUCTION, "server-secret")));
    }

    @Test
    void testCanonicalPathSkipsServerSecretComparison() {
        mockApiKey(null, null);

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.PRODUCTION, null));

        assertThat(authentication.isAuthenticated()).isTrue();
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testCanonicalPathDoesNotRequireTheManagementServerProperty() {
        mockApiKey(null, null);

        when(propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null)).thenReturn(Optional.empty());

        Authentication authentication = managementMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.PRODUCTION, null));

        assertThat(authentication.isAuthenticated()).isTrue();
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticateWithForeignApiKeyCredentialsFails() {
        ApiKeyAuthenticationToken apiKeyAuthenticationToken = ApiKeyAuthenticationToken.unauthenticated(
            ApiKeyImpl.from("key-id.api-secret"));

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> managementMcpServerApiKeyAuthenticationProvider.authenticate(apiKeyAuthenticationToken));
    }

    private ApiKeyAuthenticationToken getUnauthenticatedToken(
        Environment environment, @Nullable String mcpServerSecretKey) {

        return ApiKeyAuthenticationToken.unauthenticated(
            new McpApiKeyCredentials(environment, mcpServerSecretKey, "api-secret"));
    }

    private ApiKeyAuthenticationToken getUnauthenticatedToken(
        Environment environment, @Nullable Environment requestedEnvironment, @Nullable String mcpServerSecretKey) {

        return ApiKeyAuthenticationToken.unauthenticated(
            new McpApiKeyCredentials(environment, requestedEnvironment, mcpServerSecretKey, "api-secret"));
    }

    private void mockApiKey(@Nullable PlatformType type, @Nullable Environment environment) {
        mockApiKey(type, environment, List.of());
    }

    private void mockApiKey(
        @Nullable PlatformType type, @Nullable Environment environment, List<Long> authorityIds) {

        ApiKey apiKey = new ApiKey();

        apiKey.setId(7L);
        apiKey.setName("test");
        apiKey.setSecretKey("api-secret");

        if (type != null) {
            apiKey.setType(type);
        }

        apiKey.setEnvironment(environment);
        apiKey.setUserId(100L);

        when(apiKeyService.fetchApiKey("api-secret")).thenReturn(Optional.of(apiKey));

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(true);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getAuthorityIds()).thenReturn(authorityIds);
        when(userService.fetchUser(100L)).thenReturn(Optional.of(user));
    }
}
