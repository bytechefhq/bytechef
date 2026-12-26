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

package com.bytechef.automation.ai.a2a.server.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.mcp.McpAnonymousAuthenticationToken;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import com.bytechef.platform.security.web.mcp.McpServerDisabledException;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("HARD_CODE_PASSWORD")
@ExtendWith(OutputCaptureExtension.class)
class AutomationA2AServerApiKeyAuthenticationProviderTest {

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);
    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final A2aServerService a2aServerService = mock(A2aServerService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkspaceApiKeyService workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

    private final AutomationA2AServerApiKeyAuthenticationProvider provider =
        new AutomationA2AServerApiKeyAuthenticationProvider(
            apiKeyService, authorityService, a2aServerService, permissionService, userService,
            workspaceApiKeyService);

    @Test
    void testAuthenticateWithValidAutomationApiKeySucceeds() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        Authentication authentication = provider.authenticate(getUnauthenticatedToken());

        assertThat(authentication.isAuthenticated()).isTrue();
        verify(apiKeyService).updateLastUsedDate(7L);
    }

    @Test
    void testAuthenticateWithApiKeyOfAnotherWorkspaceFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(2L));

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()));
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateChecksWorkspaceMembershipAsTheApiKeyOwner() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        Authentication authentication = provider.authenticate(getUnauthenticatedToken());

        SecurityContext securityContext = SecurityContextHolder.getContext();

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(securityContext.getAuthentication()).isNull();
        verify(permissionService).isCurrentUserWorkspaceMember(1L);
        verify(permissionService).hasWorkspaceScope(1L, "A2A_VIEW", Environment.PRODUCTION);
    }

    @Test
    void testAuthenticateWithApiKeyOfAMemberWithoutTheViewScopeFails(CapturedOutput capturedOutput) {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        when(permissionService.hasWorkspaceScope(1L, "A2A_VIEW", Environment.PRODUCTION)).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
        assertThat(capturedOutput.getOut()).containsOnlyOnce("A2A_VIEW")
            .contains("A2A server id=11", "workspace id=1")
            .doesNotContain("@localhost.com", "secret");
    }

    @Test
    void testAuthenticateWithApiKeyOfAnOwnerNoLongerInTheWorkspaceFails(CapturedOutput capturedOutput) {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        when(permissionService.isCurrentUserWorkspaceMember(1L)).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
        assertThat(capturedOutput.getOut()).doesNotContain("A2A_VIEW");
    }

    @Test
    void testAuthenticateWithA2aServerOfNoWorkspaceFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        A2aServer a2aServer = a2aServerService.fetchA2aServer("server-secret")
            .orElseThrow();

        when(a2aServer.getWorkspaceId()).thenReturn(null);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithEnvironmentHeaderOfAnotherEnvironmentFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(
                ApiKeyAuthenticationToken.unauthenticated(
                    new McpApiKeyCredentials(
                        Environment.DEVELOPMENT, Environment.DEVELOPMENT, "server-secret", "api-secret"))));
    }

    @Test
    void testAuthenticateWithWrongTypeApiKeyFails() {
        mockApiKey(PlatformType.EMBEDDED, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> provider.authenticate(getUnauthenticatedToken()));
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithoutAuthenticationRequiredReturnsAnonymous() {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.isEnabled()).thenReturn(true);
        when(a2aServer.isAuthenticationRequired()).thenReturn(false);
        when(a2aServerService.fetchA2aServer("server-secret")).thenReturn(Optional.of(a2aServer));

        Authentication authentication = provider.authenticate(getUnauthenticatedToken());

        assertThat(authentication).isInstanceOf(McpAnonymousAuthenticationToken.class);
        assertThat(authentication.isAuthenticated()).isTrue();
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithDisabledA2aServerReportsTheServerDisabledWhenAuthenticationIsNotRequired() {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.isEnabled()).thenReturn(false);
        when(a2aServer.isAuthenticationRequired()).thenReturn(false);
        when(a2aServerService.fetchA2aServer("server-secret")).thenReturn(Optional.of(a2aServer));

        assertThatExceptionOfType(McpServerDisabledException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage(McpServerDisabledException.A2A_SERVER_MESSAGE);
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithDisabledA2aServerAndValidApiKeyReportsTheServerDisabled() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        A2aServer a2aServer = a2aServerService.fetchA2aServer("server-secret")
            .orElseThrow();

        when(a2aServer.isEnabled()).thenReturn(false);

        assertThatExceptionOfType(McpServerDisabledException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage(McpServerDisabledException.A2A_SERVER_MESSAGE);
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithDisabledA2aServerAndInvalidApiKeyFailsAsInvalidCredentials() {
        mockApiKey(PlatformType.EMBEDDED, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        A2aServer a2aServer = a2aServerService.fetchA2aServer("server-secret")
            .orElseThrow();

        when(a2aServer.isEnabled()).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithEnvironmentMismatchFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.STAGING);
        mockA2aServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> provider.authenticate(getUnauthenticatedToken()));
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithUnknownA2aServerSecretKeyFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(a2aServerService.fetchA2aServer("server-secret")).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid A2A server secret key");
    }

    @Test
    void testAuthenticateLetsAServerLookupFailurePropagate() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(a2aServerService.fetchA2aServer("server-secret"))
            .thenThrow(new IllegalStateException("database down"));

        assertThatExceptionOfType(IllegalStateException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()));
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAnonymousPrincipalIdentifiesTheServerWithoutItsSecretKey() {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.getId()).thenReturn(5L);
        when(a2aServer.isEnabled()).thenReturn(true);
        when(a2aServer.isAuthenticationRequired()).thenReturn(false);
        when(a2aServerService.fetchA2aServer("server-secret")).thenReturn(Optional.of(a2aServer));

        Authentication authentication = provider.authenticate(getUnauthenticatedToken());

        assertThat(authentication.getPrincipal()).isEqualTo("a2a-anonymous:automation:5");
        assertThat(String.valueOf(authentication)).doesNotContain("server-secret");
    }

    @Test
    void testAuthenticateWithoutA2aServerSecretKeyFails() {
        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(
                ApiKeyAuthenticationToken.unauthenticated(
                    new McpApiKeyCredentials(Environment.PRODUCTION, null, "api-secret"))))
            .withMessage("Invalid A2A server secret key");
        verifyNoInteractions(a2aServerService);
    }

    @Test
    void testAuthenticateWithoutBearerTokenFails() {
        mockA2aServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(
                ApiKeyAuthenticationToken.unauthenticated(
                    new McpApiKeyCredentials(Environment.PRODUCTION, "server-secret", null))))
            .withMessage("Authorization token does not exist");
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithUnknownApiKeyFails() {
        mockA2aServer(Environment.PRODUCTION);

        when(apiKeyService.fetchApiKey("api-secret")).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticateWithApiKeyOfADeactivatedUserFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockA2aServer(Environment.PRODUCTION);

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(false);
        when(userService.fetchUser(100L)).thenReturn(Optional.of(user));

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> provider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    private ApiKeyAuthenticationToken getUnauthenticatedToken() {
        return ApiKeyAuthenticationToken.unauthenticated(
            new McpApiKeyCredentials(Environment.PRODUCTION, "server-secret", "api-secret"));
    }

    private void mockApiKey(PlatformType type, Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(7L);
        apiKey.setName("test");
        apiKey.setSecretKey("api-secret");
        apiKey.setType(type);
        apiKey.setEnvironment(environment);
        apiKey.setUserId(100L);

        when(apiKeyService.fetchApiKey("api-secret")).thenReturn(Optional.of(apiKey));

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(true);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getAuthorityIds()).thenReturn(List.of());
        when(userService.fetchUser(100L)).thenReturn(Optional.of(user));
    }

    private void mockA2aServer(Environment environment) {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.getEnvironment()).thenReturn(environment);
        when(a2aServer.getId()).thenReturn(11L);
        when(a2aServer.getWorkspaceId()).thenReturn(1L);
        when(a2aServer.isEnabled()).thenReturn(true);
        when(a2aServer.isAuthenticationRequired()).thenReturn(true);
        when(a2aServerService.fetchA2aServer("server-secret")).thenReturn(Optional.of(a2aServer));
        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(7L)).thenReturn(Optional.of(1L));
        when(permissionService.isCurrentUserWorkspaceMember(1L)).thenAnswer(invocation -> isApiKeyOwnerCurrentUser());
        when(permissionService.hasWorkspaceScope(1L, "A2A_VIEW", Environment.PRODUCTION))
            .thenAnswer(invocation -> isApiKeyOwnerCurrentUser());
    }

    private static boolean isApiKeyOwnerCurrentUser() {
        return SecurityUtils.fetchCurrentUserLogin()
            .filter("admin@localhost.com"::equals)
            .isPresent();
    }
}
