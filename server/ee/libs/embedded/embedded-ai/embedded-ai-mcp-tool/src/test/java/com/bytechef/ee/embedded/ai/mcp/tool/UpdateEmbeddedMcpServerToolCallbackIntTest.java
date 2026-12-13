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

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class UpdateEmbeddedMcpServerToolCallbackIntTest extends AbstractEmbeddedMcpServerToolIntTest {

    private McpServer mcpServer;
    private UpdateEmbeddedMcpServerToolCallback updateEmbeddedMcpServerToolCallback;

    @BeforeEach
    void beforeEach() {
        updateEmbeddedMcpServerToolCallback = new UpdateEmbeddedMcpServerToolCallback(embeddedMcpServerFacade);

        mcpServer = createMcpServer(Environment.STAGING);
    }

    @Test
    void testChangesOnlyTheSuppliedSettings() {
        String result = callTool(", \"enabled\": false");

        assertThat(result).doesNotContain(mcpServer.getSecretKey());

        JsonNode resultNode = readResult(result);

        assertThat(resultNode.path("enabled")
            .asBoolean()).isFalse();

        McpServer updatedMcpServer = getOnlyMcpServer();

        assertThat(updatedMcpServer.isEnabled()).isFalse();
        assertThat(updatedMcpServer.getName()).isEqualTo("Support");
        assertThat(updatedMcpServer.isAuthenticationRequired()).isEqualTo(mcpServer.isAuthenticationRequired());
        assertThat(updatedMcpServer.isEnforceToolAuthorization()).isEqualTo(mcpServer.isEnforceToolAuthorization());
    }

    @Test
    void testRequiresAtLeastOneSetting() {
        JsonNode resultNode = readResult(callTool(""));

        assertThat(resultNode.path("error")
            .asString()).contains("Supply at least one of");
    }

    @Test
    void testRejectsANonBooleanSetting() {
        JsonNode resultNode = readResult(callTool(", \"enabled\": \"yes\""));

        McpServer unchangedMcpServer = getOnlyMcpServer();

        assertThat(resultNode.path("error")
            .asString()).contains("enabled must be true or false");
        assertThat(unchangedMcpServer.isEnabled()).isTrue();
    }

    private String callTool(String settings) {
        return updateEmbeddedMcpServerToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + settings + "}", toolContext(Environment.STAGING));
    }

    private McpServer getOnlyMcpServer() {
        List<McpServer> mcpServers = embeddedMcpServerFacade.getEmbeddedMcpServers();

        assertThat(mcpServers).hasSize(1);

        return mcpServers.getFirst();
    }
}
