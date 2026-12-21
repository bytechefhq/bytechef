/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import static com.bytechef.ee.embedded.ai.mcp.tool.config.EmbeddedMcpServerAgentConfigurationTest.createFactory;
import static com.bytechef.ee.embedded.ai.mcp.tool.config.EmbeddedMcpServerAgentConfigurationTest.toolNames;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolCallbacksFactory;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedMcpServerContributorConfigurationTest {

    @Test
    void testAbsentFactoryContributesNothing() {
        assertThat(mcpContributor(absent()).getToolCallbacks()).isEmpty();
    }

    @Test
    void testManagementMcpGetsEnvironmentScopedWriteToolsForEmbeddedAdminsOnly() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = mcpContributor(present());

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolCallbacks).hasSize(11)
            .allMatch(EnvironmentScopedToolCallback.class::isInstance);
        assertThat(toolNames(toolCallbacks)).contains("updateEmbeddedMcpServer");
        assertThat(mcpServerToolCallbackContributor.getPlatformTypes("getEmbeddedMcpServer"))
            .containsExactly(PlatformType.EMBEDDED);
        assertThat(mcpServerToolCallbackContributor.isAdminRequired("getEmbeddedMcpServer")).isTrue();
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("getEmbeddedMcpServer"))).hasSize(1);
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    private static McpServerToolCallbackContributor mcpContributor(
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> provider) {

        EmbeddedMcpServerMcpContributorConfiguration configuration = new EmbeddedMcpServerMcpContributorConfiguration();

        return configuration.embeddedMcpServerMcpContributor(provider);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> present() {
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(createFactory());

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }
}
