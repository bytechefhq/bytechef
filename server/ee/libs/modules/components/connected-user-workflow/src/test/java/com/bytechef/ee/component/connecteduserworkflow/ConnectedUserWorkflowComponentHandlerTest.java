/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserWorkflowComponentHandlerTest {

    @Test
    @SuppressWarnings("unchecked")
    void testGetComponentDefinition() {
        ConnectedUserWorkflowComponentHandler connectedUserWorkflowComponentHandler =
            new ConnectedUserWorkflowComponentHandler(
                mock(ObjectProvider.class), mock(ConnectedUserRunResolver.class), mock(ObjectProvider.class));

        JsonFileAssert.assertEquals(
            "definition/connected-user-workflow_v1.json", connectedUserWorkflowComponentHandler.getDefinition());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testEveryActionIsAnAgentTool() {
        ConnectedUserWorkflowComponentHandler connectedUserWorkflowComponentHandler =
            new ConnectedUserWorkflowComponentHandler(
                mock(ObjectProvider.class), mock(ConnectedUserRunResolver.class), mock(ObjectProvider.class));

        ComponentDefinition componentDefinition = connectedUserWorkflowComponentHandler.getDefinition();

        List<ClusterElementDefinition<?>> clusterElementDefinitions = componentDefinition.getClusterElements();

        assertThat(clusterElementDefinitions)
            .extracting(ClusterElementDefinition::getName)
            .containsExactly(
                "createWorkflow", "updateWorkflow", "listWorkflows", "enableWorkflow", "disableWorkflow",
                "runWorkflowNow", "deleteWorkflow");
        assertThat(clusterElementDefinitions)
            .extracting(ClusterElementDefinition::getType)
            .containsOnly(TOOLS);
    }
}
