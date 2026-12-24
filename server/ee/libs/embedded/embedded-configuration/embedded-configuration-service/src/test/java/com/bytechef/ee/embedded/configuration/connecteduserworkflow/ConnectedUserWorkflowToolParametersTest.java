/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ConnectedUserWorkflowToolParametersTest {

    private static final String FIXED_TARGET = """
        "group":"${trigger.group}","finalStepType":"acme/v1/notify"
        """;

    @Test
    void testAcceptsToolsWithTheTargetSet() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"createWorkflow_1","type":"connectedUserWorkflow/v1/createWorkflow",
                 "parameters":{PLACEHOLDER}},
                {"name":"listWorkflows_1","type":"connectedUserWorkflow/v1/listWorkflows",
                 "parameters":{"group":"${trigger.group}"}}
                """.replace("PLACEHOLDER", FIXED_TARGET));

        assertThatCode(() -> ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflow))
            .doesNotThrowAnyException();
    }

    @Test
    void testRejectsToolWithoutTheFinalStepType() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"createWorkflow_1","type":"connectedUserWorkflow/v1/createWorkflow",
                 "parameters":{"group":"group-1"}}
                """);

        assertThatThrownBy(() -> ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ConnectedUserWorkflowErrorType.TOOL_NOT_CONFIGURED.getErrorKey());
                assertThat(configurationException.getMessage())
                    .isEqualTo(
                        "Set finalStepType of createWorkflow_1 in the agent workflow. The model must not choose it.");
            });
    }

    @Test
    void testRejectsTargetTheModelChooses() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"deleteWorkflow_1","type":"connectedUserWorkflow/v1/deleteWorkflow",
                 "parameters":{"group":"=fromAi('group', 'STRING')","finalStepType":"acme/v1/notify"}}
                """);

        assertThatThrownBy(() -> ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set group of deleteWorkflow_1 in the agent workflow. The model must not choose it.");
    }

    @Test
    void testChecksToolsNestedInAnotherElement() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"approvalToolGate_1","type":"aiAgentUtils/v1/approvalToolGate",
                 "clusterElements":{"tools":[
                     {"name":"enableWorkflow_1","type":"connectedUserWorkflow/v1/enableWorkflow",
                      "parameters":{"group":" "}}]}}
                """);

        assertThatThrownBy(() -> ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set group of enableWorkflow_1 in the agent workflow. The model must not choose it.");
    }

    @Test
    void testIgnoresOtherTools() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"search_1","type":"tavily/v1/search","parameters":{"query":"=fromAi('query', 'STRING')"}}
                """);

        assertThatCode(() -> ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflow))
            .doesNotThrowAnyException();
    }

    private static Workflow createAgentWorkflow(String tools) {
        String definition = """
            {"label":"Agent","tasks":[{"name":"aiAgent_1","type":"aiAgent/v1/chat",
                                       "clusterElements":{"tools":[PLACEHOLDER]}}]}
            """.replace("PLACEHOLDER", tools);

        return new Workflow(definition, Workflow.Format.JSON);
    }
}
