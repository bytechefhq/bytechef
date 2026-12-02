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

package com.bytechef.automation.configuration.tool.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class WorkflowApplyToolUtilsTest {

    @Test
    void testIsAppCallableOnlyWithTheFlagSet() {
        assertThat(WorkflowApplyToolUtils.isAppCallable(null)).isFalse();
        assertThat(WorkflowApplyToolUtils.isAppCallable(new ToolContext(Map.of()))).isFalse();
        assertThat(
            WorkflowApplyToolUtils.isAppCallable(
                new ToolContext(Map.of(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY, false)))).isFalse();
        assertThat(
            WorkflowApplyToolUtils.isAppCallable(
                new ToolContext(Map.of(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY, true)))).isTrue();
    }

    @Test
    void testToExecutionExceptionListsTheProblemsTheMessageLeavesOut() {
        WorkflowApplyException workflowApplyException = new WorkflowApplyException(
            WorkflowApplyException.Reason.KIND, "Nothing was saved: a", List.of("a", "b"));

        ExecutionException executionException = WorkflowApplyToolUtils.toExecutionException(
            workflowApplyException, ProjectWorkflowErrorType.UPDATE_WORKFLOW);

        assertThat(executionException)
            .hasMessage("Nothing was saved: a\n- b")
            .hasCause(workflowApplyException);
        assertThat(executionException.getErrorKey()).isEqualTo(ProjectWorkflowErrorType.UPDATE_WORKFLOW.getErrorKey());
    }

    @Test
    void testToExecutionExceptionMatchesWholeProblemsOnly() {
        WorkflowApplyException workflowApplyException = new WorkflowApplyException(
            WorkflowApplyException.Reason.VALIDATION, "Nothing was saved", List.of("a"));

        ExecutionException executionException = WorkflowApplyToolUtils.toExecutionException(
            workflowApplyException, ProjectWorkflowErrorType.UPDATE_WORKFLOW);

        assertThat(executionException).hasMessage("Nothing was saved\n- a");
    }

    @Test
    void testToExecutionExceptionKeepsAMessageWithoutProblems() {
        WorkflowApplyException workflowApplyException = new WorkflowApplyException(
            WorkflowApplyException.Reason.NOT_DRAFT, "edit the DRAFT workflow wf-draft instead");

        ExecutionException executionException = WorkflowApplyToolUtils.toExecutionException(
            workflowApplyException, ProjectWorkflowErrorType.DELETE_WORKFLOW);

        assertThat(executionException).hasMessage("edit the DRAFT workflow wf-draft instead");
    }
}
