/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentTools;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentWriteMcpContributorConfigurationTest {

    private final CustomComponentWriteMcpContributorConfiguration configuration =
        new CustomComponentWriteMcpContributorConfiguration();

    @Test
    void testContributesWriteToolsWhenBeansPresent() {
        McpServerToolCallbackContributor contributor = configuration.customComponentWriteMcpContributor(
            new CustomComponentTools(mock()));

        List<String> toolNames = contributor.getToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).contains(
            "createCustomComponent", "updateCustomComponentSource", "publishCustomComponent",
            "deleteCustomComponent");
        assertThat(contributor.isAdminRequired("deleteCustomComponent")).isTrue();
    }
}
