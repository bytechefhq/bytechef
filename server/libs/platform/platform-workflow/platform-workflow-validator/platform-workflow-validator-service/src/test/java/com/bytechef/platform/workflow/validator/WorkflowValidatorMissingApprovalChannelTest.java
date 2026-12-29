/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.workflow.validator;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.NodeValidationIssue;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowIssueSeverity;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowValidatorMissingApprovalChannelTest {

    private static final String MISSING_CHANNEL_FRAGMENT = "has no channel";

    @ParameterizedTest
    @ValueSource(strings = {
        "approval/v1/requestApproval", "wait/v1/askAndWait"
    })
    void testStepWithoutChannelsWarnsOnItsNode(String type) {
        String warnings = validate(workflow(task(type, "")));

        List<NodeValidationIssue> nodeValidationIssues = NodeValidationIssueParser.parse(
            List.of(), List.of(warnings.strip()));

        assertThat(nodeValidationIssues).hasSize(1);

        NodeValidationIssue nodeValidationIssue = nodeValidationIssues.getFirst();

        assertThat(nodeValidationIssue.nodeName()).isEqualTo("step_1");
        assertThat(nodeValidationIssue.severity()).isEqualTo(WorkflowIssueSeverity.WARNING);
        assertThat(nodeValidationIssue.message()).contains(MISSING_CHANNEL_FRAGMENT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"approvalChannels\": []}", "{\"approvalChannels\": null}"
    })
    void testEmptyChannelsWarn(String clusterElements) {
        String task = task("approval/v1/requestApproval", ", \"clusterElements\": " + clusterElements);

        assertThat(validate(workflow(task))).contains(MISSING_CHANNEL_FRAGMENT);
    }

    @Test
    void testStepWithAChannelDoesNotWarn() {
        String task = task(
            "approval/v1/requestApproval",
            ", \"clusterElements\": {\"approvalChannels\": [{\"label\": \"Email\", \"name\": \"email_1\", " +
                "\"type\": \"email/v1/email\", \"parameters\": {}}]}");

        assertThat(validate(workflow(task))).doesNotContain(MISSING_CHANNEL_FRAGMENT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "wait/v1/afterTimeInterval", "aiAgent/v1/chat", "approval/requestApproval"
    })
    void testOtherStepsDoNotWarn(String type) {
        assertThat(validate(workflow(task(type, "")))).doesNotContain(MISSING_CHANNEL_FRAGMENT);
    }

    @Test
    void testNestedStepWithoutChannelsWarnsOnce() {
        String workflow = workflow(
            "{\"label\": \"Loop\", \"name\": \"loop_1\", \"type\": \"loop/v1\", \"parameters\": {\"iteratee\": [" +
                task("approval/v1/requestApproval", "") + "]}}");

        assertThat(validate(workflow)).containsOnlyOnce(MISSING_CHANNEL_FRAGMENT);
    }

    private static String task(String type, String clusterElements) {
        return "{\"label\": \"Step\", \"name\": \"step_1\", \"type\": \"" + type + "\", \"parameters\": {}" +
            clusterElements + "}";
    }

    private static String workflow(String task) {
        return """
            {
                "label": "Test Workflow",
                "triggers": [
                    {"label": "Webhook", "name": "trigger_1", "type": "webhook/v1/webhook", "parameters": {}}
                ],
                "tasks": [TASK]
            }
            """.replace("[TASK]", "[" + task + "]");
    }

    private static String validate(String workflow) {
        StringBuilder errors = new StringBuilder();
        StringBuilder warnings = new StringBuilder();

        WorkflowValidator.validateWorkflow(
            workflow, (taskType, kind) -> null, (taskType, kind, warningsBuilder) -> null, taskType -> null,
            new HashMap<>(), new HashMap<>(), new HashMap<>(), errors, warnings);

        return warnings.toString();
    }
}
