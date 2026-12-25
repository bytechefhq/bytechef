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

package com.bytechef.automation.ai.mcp.server.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.server.config.AutomationMcpServerSecurityIntTestConfiguration;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.mcp.McpAnonymousAuthenticationToken;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import com.bytechef.platform.security.web.mcp.McpServerDisabledException;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyImpl;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("HARD_CODE_PASSWORD")
@SpringBootTest(classes = AutomationMcpServerSecurityIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = AutomationMcpToolFacade.class)
@ExtendWith(OutputCaptureExtension.class)
class AutomationMcpServerApiKeyAuthenticationProviderIntTest {

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AuthorityService authorityService;

    @MockitoBean
    private McpServerService mcpServerService;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @MockitoBean
    private WorkspaceMcpServerService workspaceMcpServerService;

    private long apiKeyId;
    private AutomationMcpServerApiKeyAuthenticationProvider automationMcpServerApiKeyAuthenticationProvider;

    @BeforeEach
    void beforeEach() {
        automationMcpServerApiKeyAuthenticationProvider = new AutomationMcpServerApiKeyAuthenticationProvider(
            apiKeyService, authorityService, mcpServerService, permissionService, userService, workspaceApiKeyService,
            workspaceMcpServerService);
    }

    @AfterEach
    void afterEach() {
        apiKeyRepository.deleteAll();
    }

    @Test
    void testAuthenticateWithValidAutomationApiKeySucceeds() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        Authentication authentication = automationMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken());

        assertThat(authentication.isAuthenticated()).isTrue();
        assertApiKeyUsed();
    }

    @Test
    void testAuthenticateWithApiKeyOfAnotherWorkspaceFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKeyId)).thenReturn(Optional.of(2L));

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithApiKeyOfNoWorkspaceFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKeyId)).thenReturn(Optional.empty());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(9L)).thenReturn(Optional.empty());

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateChecksWorkspaceMembershipAsTheApiKeyOwner() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        Authentication authentication =
            automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken());

        SecurityContext securityContext = SecurityContextHolder.getContext();

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(securityContext.getAuthentication()).isNull();
        verify(permissionService).isCurrentUserWorkspaceMember(1L);
        verify(permissionService).hasWorkspaceScope(1L, "MCP_VIEW", Environment.PRODUCTION);
    }

    @Test
    void testAuthenticateWithApiKeyOfAMemberWithoutTheViewScopeFails(CapturedOutput capturedOutput) {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        when(permissionService.hasWorkspaceScope(1L, "MCP_VIEW", Environment.PRODUCTION)).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        assertApiKeyNotUsed();
        assertThat(capturedOutput.getOut()).containsOnlyOnce("MCP_VIEW")
            .contains("MCP server id=9", "workspace id=1")
            .doesNotContain("@localhost.com", "secret");
    }

    @Test
    void testAuthenticateWithApiKeyOfAnOwnerNoLongerInTheWorkspaceFails(CapturedOutput capturedOutput) {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        when(permissionService.isCurrentUserWorkspaceMember(1L)).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()))
            .withMessage("Invalid API key");
        assertApiKeyNotUsed();
        assertThat(capturedOutput.getOut()).doesNotContain("MCP_VIEW");
    }

    @Test
    void testAuthenticateWithMatchingEnvironmentHeaderSucceeds() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        Authentication authentication = automationMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken(Environment.PRODUCTION));

        assertThat(authentication.isAuthenticated()).isTrue();
    }

    @Test
    void testAuthenticateWithEnvironmentHeaderOfAnotherEnvironmentFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.DEVELOPMENT)));
        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithEnvironmentHeaderOfAnotherEnvironmentFailsEvenWhenAuthenticationIsNotRequired() {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getEnvironment()).thenReturn(Environment.PRODUCTION);
        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.getMcpServer("server-secret")).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer("server-secret")).thenReturn(Optional.of(mcpServer));

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(
                getUnauthenticatedToken(Environment.DEVELOPMENT)));
    }

    @Test
    void testAuthenticateWithWrongTypeApiKeyFails() {
        mockApiKey(PlatformType.EMBEDDED, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithoutAuthenticationRequiredReturnsAnonymous() {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getId()).thenReturn(42L);
        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.getMcpServer("server-secret")).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer("server-secret")).thenReturn(Optional.of(mcpServer));

        Authentication authentication = automationMcpServerApiKeyAuthenticationProvider.authenticate(
            getUnauthenticatedToken());

        assertThat(authentication).isInstanceOf(McpAnonymousAuthenticationToken.class);
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getAuthorities()).isEmpty();
        assertThat(authentication.getName()).isEqualTo("mcp-anonymous:automation:42");
        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithoutMcpServerSecretKeyFails() {
        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> automationMcpServerApiKeyAuthenticationProvider.authenticate(
                ApiKeyAuthenticationToken.unauthenticated(
                    new McpApiKeyCredentials(Environment.PRODUCTION, null, "api-secret"))))
            .withMessage("Invalid MCP server secret key");
        verifyNoInteractions(mcpServerService);
    }

    @Test
    void testAuthenticateWithEnvironmentMismatchFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.STAGING);
        mockMcpServer(Environment.PRODUCTION);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithDisabledMcpServerAndValidApiKeyReportsTheServerDisabled() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        McpServer mcpServer = mcpServerService.getMcpServer("server-secret");

        when(mcpServer.isEnabled()).thenReturn(false);

        assertThatExceptionOfType(McpServerDisabledException.class)
            .isThrownBy(() -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()))
            .withMessage(McpServerDisabledException.MCP_SERVER_MESSAGE);

        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithDisabledMcpServerAndInvalidApiKeyFailsAsInvalidCredentials() {
        mockApiKey(PlatformType.EMBEDDED, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        McpServer mcpServer = mcpServerService.getMcpServer("server-secret");

        when(mcpServer.isEnabled()).thenReturn(false);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithDisabledMcpServerReportsTheServerDisabledWhenAuthenticationIsNotRequired() {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);
        when(mcpServer.isEnabled()).thenReturn(false);
        when(mcpServerService.getMcpServer("server-secret")).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer("server-secret")).thenReturn(Optional.of(mcpServer));

        assertThatExceptionOfType(McpServerDisabledException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithEmbeddedMcpServerSecretKeyFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        mockMcpServer(Environment.PRODUCTION);

        McpServer mcpServer = mcpServerService.getMcpServer("server-secret");

        when(mcpServer.getType()).thenReturn(PlatformType.EMBEDDED);

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithEmbeddedMcpServerSecretKeyFailsEvenWhenAuthenticationIsNotRequired() {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getType()).thenReturn(PlatformType.EMBEDDED);
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.getMcpServer("server-secret")).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer("server-secret")).thenReturn(Optional.of(mcpServer));

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateWithUnknownMcpServerSecretKeyFails() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(mcpServerService.getMcpServer("server-secret")).thenThrow(new IllegalArgumentException());

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(getUnauthenticatedToken()));
    }

    @Test
    void testAuthenticateLetsAServerLookupFailurePropagate() {
        mockApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        when(mcpServerService.getMcpServer("server-secret")).thenThrow(new IllegalStateException("database down"));
        when(mcpServerService.fetchMcpServer("server-secret")).thenThrow(new IllegalStateException("database down"));

        ApiKeyAuthenticationToken unauthenticatedToken = getUnauthenticatedToken();

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(unauthenticatedToken));
        assertApiKeyNotUsed();
    }

    @Test
    void testAuthenticateWithForeignApiKeyCredentialsFails() {
        ApiKeyAuthenticationToken apiKeyAuthenticationToken = ApiKeyAuthenticationToken.unauthenticated(
            ApiKeyImpl.from("key-id.api-secret"));

        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> automationMcpServerApiKeyAuthenticationProvider.authenticate(apiKeyAuthenticationToken));
    }

    private void assertApiKeyNotUsed() {
        assertThat(apiKeyRepository.findAll()).allSatisfy(apiKey -> assertThat(apiKey.getLastUsedDate()).isNull());
    }

    private void assertApiKeyUsed() {
        ApiKey apiKey = apiKeyService.getApiKey(apiKeyId);

        assertThat(apiKey.getLastUsedDate()).isNotNull();
    }

    private ApiKeyAuthenticationToken getUnauthenticatedToken() {
        return ApiKeyAuthenticationToken.unauthenticated(
            new McpApiKeyCredentials(Environment.PRODUCTION, "server-secret", "api-secret"));
    }

    private ApiKeyAuthenticationToken getUnauthenticatedToken(Environment requestedEnvironment) {
        return ApiKeyAuthenticationToken.unauthenticated(
            new McpApiKeyCredentials(requestedEnvironment, requestedEnvironment, "server-secret", "api-secret"));
    }

    private void mockApiKey(PlatformType type, Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setName("test");
        apiKey.setSecretKey("api-secret");
        apiKey.setType(type);
        apiKey.setEnvironment(environment);
        apiKey.setUserId(100L);

        ApiKey savedApiKey = apiKeyRepository.save(apiKey);

        apiKeyId = savedApiKey.getId();

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(true);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getAuthorityIds()).thenReturn(List.of());
        when(userService.fetchUser(100L)).thenReturn(Optional.of(user));
    }

    private void mockMcpServer(Environment environment) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.getEnvironment()).thenReturn(environment);
        when(mcpServer.getId()).thenReturn(9L);
        when(mcpServer.isAuthenticationRequired()).thenReturn(true);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.getMcpServer("server-secret")).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer("server-secret")).thenReturn(Optional.of(mcpServer));
        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKeyId)).thenReturn(Optional.of(1L));
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(9L)).thenReturn(Optional.of(1L));
        when(permissionService.isCurrentUserWorkspaceMember(1L)).thenAnswer(invocation -> isApiKeyOwnerCurrentUser());
        when(permissionService.hasWorkspaceScope(1L, "MCP_VIEW", Environment.PRODUCTION))
            .thenAnswer(invocation -> isApiKeyOwnerCurrentUser());
    }

    private static boolean isApiKeyOwnerCurrentUser() {
        return SecurityUtils.fetchCurrentUserLogin()
            .filter("admin@localhost.com"::equals)
            .isPresent();
    }
}
