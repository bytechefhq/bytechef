/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CodeWorkflowAgentToolContributorConfigurationTest {

    @Test
    void testBuildCodeWorkflowPointsAtTheSourceToolsWhenTheyAreServed() {
        AgentToolDefinition definition = definitionsByName().get("buildCodeWorkflow");

        assertThat(definition.instructions(Set.of("updateCodeWorkflowSource")))
            .contains("createCodeWorkflow", "updateCodeWorkflowSource", "buildCodeWorkflow");
        assertThat(definition.instructions(Set.of("listProjects"))).isNull();
    }

    @Test
    void testExplainCodeWorkflowHasNoInstructions() {
        assertThat(definitionsByName().get("explainCodeWorkflow")
            .instructions(Set.of("updateCodeWorkflowSource"))).isNull();
    }

    private static Map<String, AgentToolDefinition> definitionsByName() {
        AgentToolContributor contributor = new CodeWorkflowAgentToolContributorConfiguration()
            .codeWorkflowAgentToolContributor(emptyProvider(), emptyProvider(), emptyProvider());

        List<AgentToolDefinition> definitions = contributor.getAgentToolDefinitions();

        return definitions
            .stream()
            .collect(Collectors.toMap(AgentToolDefinition::name, definition -> definition));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
