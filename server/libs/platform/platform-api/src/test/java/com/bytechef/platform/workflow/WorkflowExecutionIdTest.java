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

package com.bytechef.platform.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_INFERRED")
class WorkflowExecutionIdTest {

    @Test
    void testWithTriggerNameKeepsEveryOtherPart() {
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 3L, "uuid", "trigger_1");

        WorkflowExecutionId renamedWorkflowExecutionId = workflowExecutionId.withTriggerName("trigger_2");

        assertThat(renamedWorkflowExecutionId.getTenantId()).isEqualTo(workflowExecutionId.getTenantId());
        assertThat(renamedWorkflowExecutionId.getType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(renamedWorkflowExecutionId.getJobPrincipalId()).isEqualTo(3L);
        assertThat(renamedWorkflowExecutionId.getWorkflowUuid()).isEqualTo("uuid");
        assertThat(renamedWorkflowExecutionId.getTriggerName()).isEqualTo("trigger_2");
        assertThat(WorkflowExecutionId.parse(renamedWorkflowExecutionId.toString()))
            .usingRecursiveComparison()
            .isEqualTo(renamedWorkflowExecutionId);
    }

    @Test
    void testWithTriggerNameRejectsABlankName() {
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 3L, "uuid", "trigger_1");

        assertThatThrownBy(() -> workflowExecutionId.withTriggerName(" "))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
