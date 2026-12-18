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

package com.bytechef.ai.mcp.server.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class PlatformTypeGatedToolCallbackTest {

    private final ToolCallback delegate = mock(ToolCallback.class);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testEmbeddedApiKeyCannotCallAnAutomationTool() {
        authenticateWithEmbeddedApiKey();

        ToolCallback toolCallback = gated("listProjects", Set.of(PlatformType.AUTOMATION));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("listProjects is not available with an Embedded API key");

        verify(delegate, never()).call(anyString());
    }

    @Test
    void testEmbeddedApiKeyCallsAnEmbeddedTool() {
        authenticateWithEmbeddedApiKey();

        when(delegate.call("{}")).thenReturn("ok");

        assertThat(gated("listIntegrations", Set.of(PlatformType.EMBEDDED)).call("{}")).isEqualTo("ok");
    }

    @Test
    void testWorkspaceApiKeyCannotCallAnEmbeddedTool() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L));

        ToolCallback toolCallback = gated("listIntegrations", Set.of(PlatformType.EMBEDDED));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("listIntegrations is not available with a workspace API key");
    }

    @Test
    void testPlatformNeutralToolAcceptsBothKeyTypes() {
        when(delegate.call("{}")).thenReturn("ok");

        ToolCallback toolCallback = gated(
            "getComponentDefinition", Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED));

        authenticateWithEmbeddedApiKey();

        assertThat(toolCallback.call("{}")).isEqualTo("ok");

        SecurityContextHolder.getContext()
            .setAuthentication(
                TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L));

        assertThat(toolCallback.call("{}")).isEqualTo("ok");
    }

    @Test
    void testSignedInCallerIsNotGated() {
        TestingAuthenticationToken authentication = new TestingAuthenticationToken("admin@localhost.com", null);

        authentication.setAuthenticated(true);

        SecurityContextHolder.getContext()
            .setAuthentication(authentication);

        when(delegate.call("{}")).thenReturn("ok");

        assertThat(gated("listIntegrations", Set.of(PlatformType.EMBEDDED)).call("{}")).isEqualTo("ok");
    }

    @Test
    void testAdminApiKeyIsNotGated() {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(3L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));

        TestingAuthenticationToken authentication = new TestingAuthenticationToken(
            new McpApiKeyEntity(apiKey, "admin@localhost.com", List.of()), null, List.of());

        authentication.setAuthenticated(true);

        SecurityContextHolder.getContext()
            .setAuthentication(authentication);

        when(delegate.call("{}")).thenReturn("ok");

        assertThat(gated("listIntegrations", Set.of(PlatformType.EMBEDDED)).call("{}")).isEqualTo("ok");
    }

    @Test
    void testCallWithoutAnAuthenticatedCallerIsRefused() {
        ToolCallback toolCallback = gated("listProjects", Set.of(PlatformType.AUTOMATION));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("listProjects could not verify the caller");

        SecurityContextHolder.getContext()
            .setAuthentication(
                new AnonymousAuthenticationToken(
                    "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(IllegalStateException.class);

        verify(delegate, never()).call(anyString());
    }

    @Test
    void testWorkspaceApiKeyCannotCallAnAdminOnlyTool() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L));

        ToolCallback toolCallback = gated("createCodeWorkflow", Set.of(PlatformType.AUTOMATION), true);

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("createCodeWorkflow is available only to admins");

        verify(delegate, never()).call(anyString());
    }

    @Test
    void testAdminCallsAnAdminOnlyTool() {
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken("admin@localhost.com", null, "ROLE_ADMIN"));

        when(delegate.call("{}")).thenReturn("ok");

        assertThat(gated("createCodeWorkflow", Set.of(PlatformType.AUTOMATION), true).call("{}")).isEqualTo("ok");
    }

    @Test
    void testIsAvailableToHonorsTheKeyTypeAndTheAdminAuthority() {
        PlatformTypeGatedToolCallback adminOnlyToolCallback = gated(
            "createCodeWorkflow", Set.of(PlatformType.AUTOMATION), true);
        PlatformTypeGatedToolCallback automationToolCallback = gated(
            "listProjects", Set.of(PlatformType.AUTOMATION), false);

        Authentication workspaceApiKeyAuthentication =
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L);
        Authentication embeddedApiKeyAuthentication =
            TestMcpApiKeyAuthentications.getEmbeddedApiKeyAuthentication(Environment.STAGING);
        Authentication adminAuthentication = new TestingAuthenticationToken(
            "admin@localhost.com", null, "ROLE_ADMIN");

        assertThat(adminOnlyToolCallback.isAvailableTo(workspaceApiKeyAuthentication)).isFalse();
        assertThat(adminOnlyToolCallback.isAvailableTo(adminAuthentication)).isTrue();
        assertThat(adminOnlyToolCallback.isAvailableTo(null)).isFalse();
        assertThat(automationToolCallback.isAvailableTo(workspaceApiKeyAuthentication)).isTrue();
        assertThat(automationToolCallback.isAvailableTo(embeddedApiKeyAuthentication)).isFalse();
    }

    private void authenticateWithEmbeddedApiKey() {
        SecurityContextHolder.getContext()
            .setAuthentication(TestMcpApiKeyAuthentications.getEmbeddedApiKeyAuthentication(Environment.STAGING));
    }

    private ToolCallback gated(String toolName, Set<PlatformType> platformTypes) {
        return gated(toolName, platformTypes, false);
    }

    private PlatformTypeGatedToolCallback gated(
        String toolName, Set<PlatformType> platformTypes, boolean adminRequired) {

        when(delegate.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(toolName)
                .description(toolName)
                .inputSchema("{}")
                .build());

        return new PlatformTypeGatedToolCallback(delegate, platformTypes, adminRequired);
    }
}
