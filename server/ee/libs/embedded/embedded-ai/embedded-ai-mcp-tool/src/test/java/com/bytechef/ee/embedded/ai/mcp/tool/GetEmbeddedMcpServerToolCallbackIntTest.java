/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.readResult;
import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class GetEmbeddedMcpServerToolCallbackIntTest extends AbstractEmbeddedMcpServerToolIntTest {

    private GetEmbeddedMcpServerToolCallback getEmbeddedMcpServerToolCallback;

    @BeforeEach
    void beforeEach() {
        getEmbeddedMcpServerToolCallback = new GetEmbeddedMcpServerToolCallback(embeddedMcpServerFacade);
    }

    @Test
    void testReturnsTheServerWithItsComponentsAndToolsButNotTheSecretKey() {
        McpServer mcpServer = createMcpServer(Environment.DEVELOPMENT);

        long integrationId = createIntegration();

        McpComponent mcpComponent = createMcpComponent(mcpServer.getId(), integrationId);

        String result = getEmbeddedMcpServerToolCallback.call(
            "{\"mcpServerId\": \"" + mcpServer.getId() + "\"}", toolContext(Environment.DEVELOPMENT));

        JsonNode resultNode = readResult(result);

        assertThat(result).doesNotContain(mcpServer.getSecretKey());
        assertThat(resultNode.at("/server/id")
            .asLong()).isEqualTo(mcpServer.getId());
        assertThat(resultNode.at("/server/environment")
            .asString()).isEqualTo("DEVELOPMENT");
        assertThat(resultNode.at("/components/0/id")
            .asLong()).isEqualTo(mcpComponent.getId());
        assertThat(resultNode.at("/components/0/integrationId")
            .asLong()).isEqualTo(integrationId);
        assertThat(resultNode.at("/components/0/tools/0/name")
            .asString()).isEqualTo("sendMessage");
        assertThat(resultNode.at("/components/0/tools/0/parameters/channel")
            .asString()).isEqualTo("general");
    }

    @Test
    void testRefusesAServerOfAnotherEnvironment() {
        McpServer mcpServer = createMcpServer(Environment.PRODUCTION);

        createMcpComponent(mcpServer.getId(), createIntegration());

        String result = getEmbeddedMcpServerToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.DEVELOPMENT));

        JsonNode resultNode = readResult(result);

        assertThat(resultNode.path("error")
            .asString()).contains("was not found in the DEVELOPMENT environment");
        assertThat(resultNode.has("components")).isFalse();
    }

    @Test
    void testReportsAMemberWithoutTheScopeAsDenied() {
        McpServer mcpServer = createMcpServer(Environment.DEVELOPMENT);

        when(permissionService.isTenantAdmin()).thenReturn(false);
        when(permissionService.hasEmbeddedScope("MCP_VIEW")).thenReturn(false);

        String result = getEmbeddedMcpServerToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).path("error")
            .asString()).contains("do not have permission");
    }

    @Test
    void testAllowsANonAdminWithTheEmbeddedScope() {
        McpServer mcpServer = createMcpServer(Environment.DEVELOPMENT);

        when(permissionService.isTenantAdmin()).thenReturn(false);
        when(permissionService.hasEmbeddedScope("MCP_VIEW")).thenReturn(true);

        String result = getEmbeddedMcpServerToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).has("error")).isFalse();
        assertThat(readResult(result).has("components")).isTrue();
    }

    @Test
    void testRequiresTheServerId() {
        String result = getEmbeddedMcpServerToolCallback.call("{}", toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).path("error")
            .asString()).contains("mcpServerId is required");
    }
}
