/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class CustomComponentWriteMcpContributorConfiguration {

    @Bean
    McpServerToolCallbackContributor customComponentWriteMcpContributor(CustomComponentTools customComponentTools) {
        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.CUSTOM_COMPONENTS;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(ToolCallbacks.from(customComponentTools));
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }

            @Override
            public boolean isPlatformWide() {
                return true;
            }
        };
    }
}
