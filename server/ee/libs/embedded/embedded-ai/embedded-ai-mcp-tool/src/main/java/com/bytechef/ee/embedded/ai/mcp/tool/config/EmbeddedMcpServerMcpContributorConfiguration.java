/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class EmbeddedMcpServerMcpContributorConfiguration {

    private static final String INSTRUCTIONS = ToolInstructionsUtils.read("instructions_embedded_mcp_server_mcp.txt");

    @Bean
    McpServerToolCallbackContributor embeddedMcpServerMcpContributor(
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> embeddedMcpServerToolCallbacksFactoryProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.contains("getEmbeddedMcpServer")) {
                    return List.of();
                }

                return List.of(INSTRUCTIONS);
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                EmbeddedMcpServerToolCallbacksFactory embeddedMcpServerToolCallbacksFactory =
                    embeddedMcpServerToolCallbacksFactoryProvider.getIfAvailable();

                if (embeddedMcpServerToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : embeddedMcpServerToolCallbacksFactory.writeToolCallbacks()) {
                    toolCallbacks.add(new EnvironmentScopedToolCallback(toolCallback));
                }

                return toolCallbacks;
            }
        };
    }
}
