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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.tool.GrantingPermissionService;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
@ExtendWith(ObjectMapperSetupExtension.class)
class ScriptToolsTest {

    private static final long FOREIGN_PROJECT_ID = 9L;
    private static final long OWN_PROJECT_ID = 7L;

    @Mock
    private ProjectOwnershipService projectOwnershipService;

    @Mock
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private ScopedConnectionGuard scopedConnectionGuard;

    @Mock
    private WorkflowValidatorFacade workflowValidatorFacade;

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class ScopedProjectTest {

        @BeforeEach
        void beforeEach() {
            EnvironmentContext.set(Environment.DEVELOPMENT);
        }

        @AfterEach
        void afterEach() {
            EnvironmentContext.clear();
        }

        @Test
        void testUpdateScriptComponentCodeRejectsAWorkflowOfAnotherProject() {
            when(projectWorkflowService.getWorkflowProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflow(FOREIGN_PROJECT_ID, 1, "wf-uuid-1"));

            ScriptTools scriptTools = newTools();

            assertThatCode(
                () -> scriptTools.updateScriptComponentCode("wf-uuid-1", "code", "script_1", scopedToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("was not found in this chat's project");

            verify(projectWorkflowFacade, never()).getProjectWorkflow(anyString());
        }

        @Test
        void testFailedUpdateLogsNoPartOfTheCode(CapturedOutput capturedOutput) {
            when(projectWorkflowService.getWorkflowProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflow(OWN_PROJECT_ID, 1, "wf-uuid-1"));
            when(projectWorkflowFacade.getProjectWorkflow("wf-uuid-1"))
                .thenThrow(new IllegalStateException("Unrecognized token 'secret-token'"));

            ScriptTools scriptTools = newTools();

            assertThatCode(
                () -> scriptTools.updateScriptComponentCode("wf-uuid-1", "code", "script_1", scopedToolContext()))
                    .isInstanceOf(ExecutionException.class);

            assertThat(capturedOutput.getAll()).contains("Failed to update Script component")
                .doesNotContain("secret-token");
        }

        @Test
        void testUpdateScriptComponentCodeUpdatesAWorkflowOfItsOwnProject() {
            when(projectWorkflowService.getWorkflowProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflow(OWN_PROJECT_ID, 1, "wf-uuid-1"));

            Workflow workflow = new Workflow(
                "wf-uuid-1",
                "{\"tasks\": [{\"name\": \"script_1\", \"type\": \"script/v1/javascript\", " +
                    "\"parameters\": {\"script\": \"old code\"}}]}",
                Workflow.Format.JSON);

            when(projectWorkflowFacade.getProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflowDTO(workflow, new ProjectWorkflow(55L), false));
            when(projectWorkflowFacade.updateWorkflow(eq("wf-uuid-1"), anyString(), anyInt()))
                .thenReturn(new ProjectWorkflowDTO(workflow, new ProjectWorkflow(55L), false));

            WorkflowInfo workflowInfo = newTools().updateScriptComponentCode(
                "wf-uuid-1", "new code", "script_1", scopedToolContext());

            assertThat(workflowInfo.definition()).contains("new code")
                .doesNotContain("old code");
            verify(projectWorkflowFacade).updateWorkflow(
                eq("wf-uuid-1"), argThat(definition -> definition.contains("new code")), anyInt());
        }

        @Test
        void testUpdateScriptComponentCodeSavesNothingWhenTheDefinitionHasErrors() {
            when(projectWorkflowService.getWorkflowProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflow(OWN_PROJECT_ID, 1, "wf-uuid-1"));

            Workflow workflow = new Workflow(
                "wf-uuid-1",
                "{\"tasks\": [{\"name\": \"script_1\", \"type\": \"script/v1/javascript\", " +
                    "\"parameters\": {\"script\": \"old code\"}}]}",
                Workflow.Format.JSON);

            when(projectWorkflowFacade.getProjectWorkflow("wf-uuid-1"))
                .thenReturn(new ProjectWorkflowDTO(workflow, new ProjectWorkflow(55L), false));
            when(workflowValidatorFacade.validateWorkflow(anyString(), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[script_1] Field 'input' is required"), List.of()));

            ScriptTools scriptTools = newTools(workflowValidatorFacade);

            assertThatCode(
                () -> scriptTools.updateScriptComponentCode("wf-uuid-1", "new code", "script_1", scopedToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("Nothing was saved")
                    .hasMessageContaining("[script_1] Field 'input' is required");

            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }
    }

    private ScriptTools newTools() {
        return newTools(null);
    }

    @SuppressWarnings("unchecked")
    private ScriptTools newTools(WorkflowValidatorFacade workflowValidatorFacade) {
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider = mock(ObjectProvider.class);

        if (workflowValidatorFacade != null) {
            when(workflowValidatorFacadeProvider.getIfAvailable()).thenReturn(workflowValidatorFacade);
        }

        return new ScriptTools(
            projectWorkflowFacade,
            new ScopedProjectGuard(new GrantingPermissionService(), projectOwnershipService, projectWorkflowService,
                scopedConnectionGuard),
            workflowValidatorFacadeProvider);
    }

    private static ToolContext scopedToolContext() {
        return new ToolContext(Map.of(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID));
    }
}
