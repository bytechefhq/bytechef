/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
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
class ChatWorkflowToolParametersTest {

    private static final String FIXED_TARGET = """
        "chatId":"${trigger.chatId}","deliveryUrl":"https://example.com/chat","signingSecret":"${trigger.secret}",
        "postMessageType":"crewline/v1/postMessage"
        """;

    @Test
    void testAcceptsToolsWithTheTargetSet() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"createWorkflow_1","type":"connectedUserWorkflow/v1/createWorkflow",
                 "parameters":{PLACEHOLDER}},
                {"name":"listWorkflows_1","type":"connectedUserWorkflow/v1/listWorkflows",
                 "parameters":{"chatId":"${trigger.chatId}"}}
                """.replace("PLACEHOLDER", FIXED_TARGET));

        assertThatCode(() -> ChatWorkflowToolParameters.checkTargetIsFixed(workflow))
            .doesNotThrowAnyException();
    }

    @Test
    void testRejectsToolWithoutTheSigningSecret() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"createWorkflow_1","type":"connectedUserWorkflow/v1/createWorkflow",
                 "parameters":{"chatId":"chat-1","deliveryUrl":"https://example.com/chat",
                               "postMessageType":"crewline/v1/postMessage"}}
                """);

        assertThatThrownBy(() -> ChatWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.HOST_APP_NOT_CONFIGURED.getErrorKey());
                assertThat(configurationException.getMessage())
                    .isEqualTo(
                        "Set signingSecret of createWorkflow_1 in the agent workflow. The model must not choose it.");
            });
    }

    @Test
    void testRejectsTargetTheModelChooses() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"deleteWorkflow_1","type":"connectedUserWorkflow/v1/deleteWorkflow",
                 "parameters":{"chatId":"=fromAi('chatId', 'STRING')","deliveryUrl":"https://example.com/chat",
                               "signingSecret":"secret","postMessageType":"crewline/v1/postMessage"}}
                """);

        assertThatThrownBy(() -> ChatWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set chatId of deleteWorkflow_1 in the agent workflow. The model must not choose it.");
    }

    @Test
    void testChecksToolsNestedInAnotherElement() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"approvalGate_1","type":"aiAgentUtils/v1/approvalGate",
                 "clusterElements":{"tools":[
                     {"name":"enableWorkflow_1","type":"connectedUserWorkflow/v1/enableWorkflow",
                      "parameters":{"chatId":" "}}]}}
                """);

        assertThatThrownBy(() -> ChatWorkflowToolParameters.checkTargetIsFixed(workflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set chatId of enableWorkflow_1 in the agent workflow. The model must not choose it.");
    }

    @Test
    void testIgnoresOtherTools() {
        Workflow workflow = createAgentWorkflow(
            """
                {"name":"search_1","type":"tavily/v1/search","parameters":{"query":"=fromAi('query', 'STRING')"}}
                """);

        assertThatCode(() -> ChatWorkflowToolParameters.checkTargetIsFixed(workflow))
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
