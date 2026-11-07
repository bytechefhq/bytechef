/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentAgentToolContributorConfigurationTest {

    @Test
    void testOnlyTheBuildAgentServedOnTheManagementMcpServerIsOutsideAWorkspace() {
        List<AgentToolDefinition> definitions = new CustomComponentAgentToolContributorConfiguration()
            .customComponentAgentToolContributor(
                emptyProvider(), emptyProvider(), CustomComponentAgentToolContributorConfigurationTest
                    .<SubAgentChatModelResolver>emptyProvider())
            .getAgentToolDefinitions();

        Map<String, Boolean> workspaceScopedByName = definitions.stream()
            .collect(Collectors.toMap(AgentToolDefinition::name, AgentToolDefinition::workspaceScoped));

        assertThat(workspaceScopedByName)
            .containsEntry("buildCustomComponent", false)
            .containsEntry("explainCustomComponent", true);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
