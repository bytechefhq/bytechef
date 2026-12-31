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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.GrantingPermissionService;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker.Issue;
import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowCheck;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationType;
import com.bytechef.automation.configuration.tool.model.WorkflowSaveInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSummaryInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowTaskPositionInput;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutTask;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowEditResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.DefaultToolCallResultConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;

/**
 * @author Marko Kriskovic
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class ProjectWorkflowToolsTest {

    private static final String DEFINITION = """
        {"label": "My Flow", "triggers": [], "tasks": []}""";

    private static final String WORKFLOW_DTO_DEFINITION = """
        {"label": "My Flow", "tasks": []}""";

    private static final long WORKSPACE_ID = 1L;

    @Mock
    private ComponentDefinitionFacade componentDefinitionFacade;

    @Mock
    private ProjectFacade projectFacade;

    @Mock
    private PersistedWorkflowChecker persistedWorkflowChecker;

    @Mock
    private ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider;

    @Mock
    private ProjectOwnershipService projectOwnershipService;

    @Mock
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private ScopedConnectionGuard scopedConnectionGuard;

    @Mock
    private ToolContext toolContext;

    @Mock
    private ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider;

    @Mock
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Mock
    private WorkspaceFacade workspaceFacade;

    @BeforeEach
    void beforeEach() {
        EnvironmentContext.set(Environment.DEVELOPMENT);

        lenient().when(projectWorkflowService.getWorkflowProjectWorkflow(anyString()))
            .thenAnswer(invocation -> buildProjectWorkflow(1L, 1L, invocation.getArgument(0)));
    }

    @AfterEach
    void afterEach() {
        EnvironmentContext.clear();
    }

    @Nested
    class ValidationTest {

        @Mock
        private WorkflowValidatorFacade workflowValidatorFacade;

        @Test
        void testCreateProjectWorkflowSavesNothingWhenTheDefinitionHasErrors() {
            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_1] Field 'channel' is required"), List.of()));

            ProjectWorkflowTools tools = newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade);

            assertThatCode(() -> tools.createProjectWorkflow(7L, DEFINITION, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Nothing was saved")
                .hasMessageContaining("[slack_1] Field 'channel' is required");

            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), anyString());
            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }

        @Test
        void testUpdateWorkflowSavesNothingWhenTheFacadeReportsValidationErrors() {
            String savingError = "[slack_1] Field 'channel' is required";

            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-uuid-2"), eq(DEFINITION), eq(3), isNull(), anyLong(), isNull()))
                    .thenThrow(
                        new WorkflowApplyException(
                            WorkflowApplyException.Reason.VALIDATION,
                            "Nothing was saved: the workflow definition has 1 validation error(s).\n- " + savingError,
                            List.of(savingError)));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessage("Nothing was saved: the workflow definition has 1 validation error(s).\n- " + savingError);

            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }

        @Test
        void testCreateProjectWorkflowSavesADefinitionThatRefersToAResourceTheUserHasYetToCreate() {
            String missingResource = "Resource referenced by property 'knowledgeBaseId' is not available: 1";

            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[rag_1] " + missingResource), List.of(),
                    List.of(
                        new WorkflowValidatorFacade.NodeValidationIssue(
                            "rag_1", "knowledgeBaseId", WorkflowValidatorFacade.WorkflowIssueKind.MISSING_RESOURCE,
                            WorkflowValidatorFacade.WorkflowIssueSeverity.ERROR, missingResource))));
            when(projectWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(buildProjectWorkflow(55L, 7L, "wf-1"));

            ProjectWorkflowInfo projectWorkflowInfo =
                newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade)
                    .createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo.workflowId()).isEqualTo("wf-1");
        }

        @Test
        void testCreateProjectWorkflowReturnsTheWarningsOfTheSavedDefinition() {
            String warning = "[slack_1] Property 'newIssue_1.user.login' might not exist in the output of " +
                "'github/v1/newIssue'";

            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of(warning)));
            when(projectWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(buildProjectWorkflow(55L, 7L, "wf-1"));

            ProjectWorkflowInfo projectWorkflowInfo =
                newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade)
                    .createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo.warnings()).containsExactly(warning);
        }

        @Test
        void testUpdateWorkflowReturnsTheWarningsTheFacadeReports() {
            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-uuid-2"), eq(DEFINITION), eq(3), isNull(), anyLong(), isNull()))
                    .thenReturn(
                        new WorkflowApplyResultDTO(
                            buildDto("wf-uuid-2", 88L, 4), List.of("[slack_1] Property 'text' is empty")));

            WorkflowSaveInfo workflowSaveInfo =
                newTools().updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(4);
            assertThat(workflowSaveInfo.warnings()).containsExactly("[slack_1] Property 'text' is empty");
        }

        @Test
        void testUpdateWorkflowAppliesInTheToolContextEnvironment() {
            stubApply("wf-uuid-2", 88L, 3);

            ToolContext environmentToolContext = new ToolContext(
                Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L));

            newTools().updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, environmentToolContext);

            verify(projectWorkflowFacade).applyWorkflow("wf-uuid-2", DEFINITION, 3, null, 2L, null);
        }

        @Test
        void testUpdateWorkflowAppliesInTheEnvironmentBoundToTheThread() {
            stubApply("wf-uuid-2", 88L, 3);

            newTools().updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, new ToolContext(Map.of()));

            verify(projectWorkflowFacade).applyWorkflow("wf-uuid-2", DEFINITION, 3, null, 0L, null);
        }

        @Test
        void testUpdateWorkflowNeverValidatesItself() {
            stubApply("wf-uuid-2", 88L, 3);

            newTools(null, workflowValidatorFacade).updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext);

            verifyNoInteractions(workflowValidatorFacade);
        }

        @Test
        void testSaveWorkflowTestConnectionDescriptionPointsToListConnections() {
            ToolCallback[] toolCallbacks = ToolCallbacks.from(newTools());

            String description = null;

            for (ToolCallback toolCallback : toolCallbacks) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                if ("saveWorkflowTestConnection".equals(toolDefinition.name())) {
                    description = toolDefinition.description();
                }
            }

            assertThat(description)
                .contains("listConnections")
                .doesNotContain("selectConnection")
                .doesNotContain("createConnection");
        }
    }

    @Nested
    class AppCallableTest {

        private static final String NOT_DRAFT_MESSAGE =
            "Workflow wf-published belongs to published version 1 of project 7 and cannot be edited; edit the " +
                "DRAFT workflow wf-draft instead";

        @Test
        void testUpdateWorkflowRefusesAPublishedWorkflowInAppCallableMode() {
            stubAppCallableMode();

            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-published"), eq(DEFINITION), eq(1), isNull(), anyLong(), isNull()))
                    .thenThrow(new WorkflowApplyException(WorkflowApplyException.Reason.NOT_DRAFT, NOT_DRAFT_MESSAGE));

            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.updateWorkflow("wf-published", DEFINITION, 1, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("edit the DRAFT workflow wf-draft");

            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }

        @Test
        void testDeleteWorkflowRefusesAPublishedWorkflowInAppCallableMode() {
            stubAppCallableMode();

            when(projectWorkflowFacade.getProjectWorkflow("wf-published")).thenReturn(buildDto("wf-published", 55L, 1));
            doThrow(new WorkflowApplyException(WorkflowApplyException.Reason.NOT_DRAFT, NOT_DRAFT_MESSAGE))
                .when(projectWorkflowFacade)
                .checkDraft("wf-published");

            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.deleteWorkflow("wf-published", toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("edit the DRAFT workflow wf-draft");

            verify(projectWorkflowFacade, never()).deleteWorkflow(anyString());
        }

        @Test
        void testUpdateWorkflowDeniedByTheFacadeNamesNoDraft() {
            stubAppCallableMode();

            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-published"), eq(DEFINITION), eq(1), isNull(), anyLong(), isNull()))
                    .thenThrow(new AccessDeniedException("Access Denied"));

            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.updateWorkflow("wf-published", DEFINITION, 1, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageNotContaining("DRAFT");

            verify(projectWorkflowFacade, never()).checkDraft(anyString());
        }

        @Test
        void testDeleteWorkflowDeniedByTheFacadeNeverReachesTheDraftCheck() {
            stubAppCallableMode();

            when(projectWorkflowFacade.getProjectWorkflow("wf-published"))
                .thenThrow(new AccessDeniedException("Access Denied"));

            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.deleteWorkflow("wf-published", toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageNotContaining("DRAFT");

            verify(projectWorkflowFacade, never()).checkDraft(anyString());
        }

        @Test
        void testDeleteWorkflowOutsideAppCallableModeSkipsTheDraftCheck() {
            when(projectWorkflowFacade.getProjectWorkflow("wf-published")).thenReturn(buildDto("wf-published", 55L, 1));

            newTools().deleteWorkflow("wf-published", new ToolContext(Map.of()));

            verify(projectWorkflowFacade, never()).checkDraft(anyString());
            verify(projectWorkflowFacade).deleteWorkflow("wf-published");
        }

        @Test
        void testDeleteWorkflowDropsTheDeletedWorkflowFromTheCaptureHolder() {
            List<Map<String, Object>> captures = Collections.synchronizedList(new ArrayList<>());

            captures.add(Map.of("workflowId", "wf-uuid-1"));
            captures.add(Map.of("workflowId", "wf-uuid-2"));
            captures.add(Map.of("workflowId", "wf-uuid-1"));

            when(toolContext.getContext())
                .thenReturn(Map.of("bytechef.workflowEditor.persistedWorkflows", captures));
            when(projectWorkflowFacade.getProjectWorkflow("wf-uuid-1")).thenReturn(buildDto("wf-uuid-1", 55L, 1));

            ProjectWorkflowTools tools = newTools();

            tools.deleteWorkflow("wf-uuid-1", toolContext);

            assertThat(captures)
                .extracting(capture -> capture.get("workflowId"))
                .containsExactly("wf-uuid-2");
        }

        private void stubAppCallableMode() {
            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.APP_CALLABLE_KEY, true));
        }
    }

    @Nested
    class PersistedWorkflowCaptureTest {

        @Test
        void testCreateProjectWorkflowCapturesPersistedIds() {
            List<Map<String, Object>> captures = Collections.synchronizedList(new ArrayList<>());

            when(toolContext.getContext())
                .thenReturn(Map.of("bytechef.workflowEditor.persistedWorkflows", captures));

            ProjectWorkflow projectWorkflow = buildProjectWorkflow(55L, 7L, "wf-uuid-1");

            when(projectWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(projectWorkflow);

            ProjectWorkflowTools tools = newTools();

            tools.createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(captures).hasSize(1);
            assertThat(captures.get(0))
                .containsEntry("created", true)
                .containsEntry("workflowId", "wf-uuid-1")
                .containsEntry("projectId", 7L)
                .containsEntry("projectWorkflowId", 55L)
                .containsEntry("name", "My Flow");
        }

        @Test
        void testUpdateWorkflowCapturesPersistedIds() {
            List<Map<String, Object>> captures = Collections.synchronizedList(new ArrayList<>());

            when(toolContext.getContext())
                .thenReturn(Map.of("bytechef.workflowEditor.persistedWorkflows", captures));

            stubApply("wf-uuid-2", 88L, 3);

            when(projectWorkflowFacade.getWorkflowProjectId("wf-uuid-2")).thenReturn(9L);

            ProjectWorkflowTools tools = newTools();

            tools.updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext);

            assertThat(captures).hasSize(1);
            assertThat(captures.get(0))
                .containsEntry("created", false)
                .containsEntry("workflowId", "wf-uuid-2")
                .containsEntry("projectId", 9L)
                .containsEntry("projectWorkflowId", 88L);
        }

        @Test
        void testUpdateWorkflowSucceedsWhenProjectIdLookupThrows() {
            stubApply("wf-uuid-2", 88L, 3);

            when(projectWorkflowFacade.getWorkflowProjectId("wf-uuid-2"))
                .thenThrow(new RuntimeException("lookup boom"));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext))
                .doesNotThrowAnyException();
        }

        @Test
        void testCreateProjectWorkflowFillsTheEmptyWorkflowTheBuildRequestNamed() {
            List<Map<String, Object>> captures = Collections.synchronizedList(new ArrayList<>());

            when(toolContext.getContext()).thenReturn(Map.of(
                "bytechef.workflowEditor.persistedWorkflows", captures,
                "bytechef.workflowEditor.targetWorkflowId", "wf-target"));
            when(projectWorkflowFacade.getWorkflowProjectId("wf-target")).thenReturn(7L);
            when(projectWorkflowFacade.getProjectWorkflow("wf-target")).thenReturn(buildDto("wf-target", 66L, 2));
            when(projectWorkflowFacade.updateWorkflow("wf-target", DEFINITION, 2))
                .thenReturn(buildDto("wf-target", 66L, 3));

            ProjectWorkflowInfo projectWorkflowInfo = newTools().createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo.workflowId()).isEqualTo("wf-target");
            assertThat(captures).hasSize(1);
            assertThat(captures.get(0))
                .containsEntry("created", false)
                .containsEntry("workflowId", "wf-target");

            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), anyString());
        }

        @Test
        void testCreateProjectWorkflowLeavesANamedWorkflowThatAlreadyHasTasks() {
            Workflow workflow = new Workflow(
                "wf-target", """
                    {"label": "Built", "tasks": [{"name": "logger_1", "type": "logger/v1/info", "parameters": {}}]}""",
                Workflow.Format.JSON);

            when(toolContext.getContext()).thenReturn(Map.of("bytechef.workflowEditor.targetWorkflowId", "wf-target"));
            when(projectWorkflowFacade.getWorkflowProjectId("wf-target")).thenReturn(7L);
            when(projectWorkflowFacade.getProjectWorkflow("wf-target"))
                .thenReturn(new ProjectWorkflowDTO(workflow, new ProjectWorkflow(66L), false));
            when(projectWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(buildProjectWorkflow(55L, 7L, "wf-new"));

            ProjectWorkflowInfo projectWorkflowInfo = newTools().createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo.workflowId()).isEqualTo("wf-new");

            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }

        @Test
        void testCreateProjectWorkflowIgnoresANamedWorkflowOfAnotherProject() {
            when(toolContext.getContext()).thenReturn(Map.of("bytechef.workflowEditor.targetWorkflowId", "wf-target"));
            when(projectWorkflowFacade.getWorkflowProjectId("wf-target")).thenReturn(8L);
            when(projectWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(buildProjectWorkflow(55L, 7L, "wf-new"));

            ProjectWorkflowInfo projectWorkflowInfo = newTools().createProjectWorkflow(7L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo.workflowId()).isEqualTo("wf-new");

            verify(projectWorkflowFacade, never()).getProjectWorkflow("wf-target");
        }
    }

    @Nested
    class WorkflowArtifactRecordingTest {

        @Test
        void testCreateProjectWorkflowRecordsCreatedArtifact() {
            ToolArtifactRecorder toolArtifactRecorder = mock(ToolArtifactRecorder.class);

            when(projectWorkflowFacade.addWorkflow(5L, DEFINITION))
                .thenReturn(buildProjectWorkflow(11L, 5L, "wf-1"));

            newTools(toolArtifactRecorder).createProjectWorkflow(5L, DEFINITION, toolContext);

            verify(toolArtifactRecorder).recordWorkflowArtifact(toolContext, true, "wf-1", 5L, 11L, "My Flow");
        }

        @Test
        void testUpdateWorkflowRecordsUpdatedArtifact() {
            ToolArtifactRecorder toolArtifactRecorder = mock(ToolArtifactRecorder.class);

            stubUpdate();

            newTools(toolArtifactRecorder).updateWorkflow("wf-1", DEFINITION, 3, null, null, toolContext);

            verify(toolArtifactRecorder).recordWorkflowArtifact(toolContext, false, "wf-1", 5L, 11L, "My Flow");
        }

        @Test
        void testRecorderFailureDoesNotFailUpdateWorkflow() {
            ToolArtifactRecorder toolArtifactRecorder = mock(ToolArtifactRecorder.class);

            doThrow(new IllegalStateException("db down")).when(toolArtifactRecorder)
                .recordWorkflowArtifact(any(), anyBoolean(), any(), anyLong(), any(), any());

            stubUpdate();

            WorkflowSaveInfo workflowSaveInfo = newTools(toolArtifactRecorder)
                .updateWorkflow("wf-1", DEFINITION, 3, null, null, toolContext);

            assertThat(workflowSaveInfo).isNotNull();

            verify(toolArtifactRecorder).recordWorkflowArtifact(toolContext, false, "wf-1", 5L, 11L, "My Flow");
        }

        @Test
        void testRecorderFailureDoesNotFailCreateProjectWorkflow() {
            ToolArtifactRecorder toolArtifactRecorder = mock(ToolArtifactRecorder.class);

            doThrow(new IllegalStateException("db down")).when(toolArtifactRecorder)
                .recordWorkflowArtifact(any(), anyBoolean(), any(), anyLong(), any(), any());

            when(projectWorkflowFacade.addWorkflow(5L, DEFINITION))
                .thenReturn(buildProjectWorkflow(11L, 5L, "wf-1"));

            ProjectWorkflowInfo projectWorkflowInfo = newTools(toolArtifactRecorder)
                .createProjectWorkflow(5L, DEFINITION, toolContext);

            assertThat(projectWorkflowInfo).isNotNull();

            verify(toolArtifactRecorder).recordWorkflowArtifact(toolContext, true, "wf-1", 5L, 11L, "My Flow");
        }

        @Test
        void testNoRecorderBeanIsIgnored() {
            stubUpdate();

            ProjectWorkflowTools tools = newTools(mock(ToolArtifactRecorder.class));

            assertThatCode(() -> tools.updateWorkflow("wf-1", DEFINITION, 3, null, null, toolContext))
                .doesNotThrowAnyException();
        }

        private void stubUpdate() {
            stubApply("wf-1", 11L, 3);

            when(projectWorkflowFacade.getWorkflowProjectId("wf-1")).thenReturn(5L);
        }
    }

    @Nested
    class UpdateWorkflowTest {

        @Test
        void testUpdateWorkflowPassesTheVersionTheAgentReadAndReturnsTheNewVersion() {
            stubApply("wf-uuid-2", 88L, 3);

            WorkflowSaveInfo workflowSaveInfo = newTools().updateWorkflow(
                "wf-uuid-2", DEFINITION, 3, null, null, toolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(4);
        }

        @Test
        void testUpdateWorkflowWithADefinitionReturnsTheSameJsonAsBefore() {
            stubApply("wf-uuid-2", 88L, 3);

            WorkflowSaveInfo workflowSaveInfo =
                newTools().updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext);

            assertThat(new DefaultToolCallResultConverter().convert(workflowSaveInfo, WorkflowSaveInfo.class))
                .isEqualTo(
                    """
                        {"id":"wf-uuid-2","project_workflow_id":88,"name":"My Flow","version":4,"warnings":[]}""");
        }

        @Test
        void testUpdateWorkflowRejectsAStaleVersion() {
            String versionConflictMessage =
                "Workflow wf-uuid-2 was modified after version 3 was read (current version 5), so nothing was " +
                    "written. Call getWorkflow to re-read it, re-apply your changes to the current definition and " +
                    "retry updateWorkflow with the current version.";

            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-uuid-2"), eq(DEFINITION), eq(3), isNull(), anyLong(), isNull()))
                    .thenThrow(
                        new WorkflowApplyException(
                            WorkflowApplyException.Reason.VERSION_CONFLICT, versionConflictMessage));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(versionConflictMessage);

            verify(projectWorkflowFacade, never()).updateWorkflow(any(), any(), anyInt());
        }

        @Test
        void testUpdateWorkflowPassesKindAndAllowedComponentsToFacade() {
            Set<String> allowedComponentNames = Set.of("slack");

            ToolContext allowListToolContext = new ToolContext(
                Map.of(
                    AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L,
                    AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, allowedComponentNames));

            when(projectWorkflowFacade.applyWorkflow(
                "wf-uuid-2", DEFINITION, 3, WorkflowKind.SCHEDULED, 2L, allowedComponentNames))
                    .thenReturn(new WorkflowApplyResultDTO(buildDto("wf-uuid-2", 88L, 4), List.of()));

            WorkflowSaveInfo workflowSaveInfo = newTools().updateWorkflow(
                "wf-uuid-2", DEFINITION, 3, null, WorkflowKind.SCHEDULED, allowListToolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(4);

            verify(projectWorkflowFacade).applyWorkflow(
                "wf-uuid-2", DEFINITION, 3, WorkflowKind.SCHEDULED, 2L, allowedComponentNames);
        }

        @Test
        void testUpdateWorkflowReportsFacadeProblems() {
            when(projectWorkflowFacade.applyWorkflow(
                eq("wf-uuid-2"), eq(DEFINITION), eq(3), isNull(), anyLong(), isNull()))
                    .thenThrow(
                        new WorkflowApplyException(
                            WorkflowApplyException.Reason.VALIDATION, "Nothing was saved", List.of("a", "b")));

            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.updateWorkflow("wf-uuid-2", DEFINITION, 3, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Nothing was saved")
                .hasMessageContaining("- a")
                .hasMessageContaining("- b");
        }
    }

    @Nested
    class GetWorkflowViewTest {

        private static final String VIEW_DEFINITION = """
            {"label": "Flow", "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}], "tasks": [
                {"name": "condition_1", "type": "condition/v1", "parameters": {"caseTrue": [
                    {"name": "slack_1", "type": "slack/v1/send", "parameters": {"text": "hi"}}]}},
                {"name": "gmail_1", "type": "gmail/v1/send"}]}""";

        @BeforeEach
        void beforeEach() {
            ProjectWorkflowDTO projectWorkflowDTO = buildDtoWithDefinition("wf-view", VIEW_DEFINITION, 3);

            lenient().when(projectWorkflowFacade.getProjectWorkflow("wf-view"))
                .thenReturn(projectWorkflowDTO);
        }

        @Test
        void testGetWorkflowWithoutViewIsUnchanged() {
            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-view", null, null, toolContext);

            assertThat(JsonUtils.readMap(JsonUtils.write(workflowInfo))).containsOnlyKeys(
                "id", "project_workflow_id", "workflow_uuid", "name", "description", "definition", "version",
                "created_date", "last_modified_date");
            assertThat(workflowInfo.definition()).isEqualTo(VIEW_DEFINITION);
            assertThat(newTools().getWorkflow("wf-view", WorkflowView.FULL, null, toolContext)).isEqualTo(workflowInfo);
        }

        @Test
        void testGetWorkflowOutlineHasNoDefinition() {
            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-view", WorkflowView.OUTLINE, null, toolContext);

            assertThat(workflowInfo.definition()).isNull();
            assertThat(workflowInfo.nodes()).isNull();
            assertThat(workflowInfo.outline()).startsWith("version 3 | label \"Flow\"\ntrigger  trigger_1");
        }

        @Test
        void testGetWorkflowNodeNamesReturnsOnlyThoseNodes() {
            WorkflowInfo workflowInfo = newTools().getWorkflow(
                "wf-view", null, List.of("slack_1", "gmail_1"), toolContext);

            assertThat(workflowInfo.definition()).isNull();
            assertThat(workflowInfo.outline()).contains("task  slack_1  slack/v1/send");
            assertThat(workflowInfo.nodes()).containsOnlyKeys("slack_1", "gmail_1");
            assertThat(workflowInfo.nodes())
                .extractingByKey("slack_1")
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("type", "slack/v1/send");
        }

        @Test
        void testGetWorkflowNodeNamesUnknownNameNamesTheClosest() {
            ProjectWorkflowTools tools = newTools();

            assertThatThrownBy(() -> tools.getWorkflow("wf-view", null, List.of("slak_1"), toolContext))
                .hasMessageContaining("did you mean 'slack_1'?");
        }

        @Test
        void testGetWorkflowOutlineCarriesCheckerMarkers() {
            when(persistedWorkflowCheckerProvider.getIfAvailable()).thenReturn(persistedWorkflowChecker);
            when(persistedWorkflowChecker.check("wf-view")).thenReturn(List.of(new Issue("slack_1", "bad", false)));
            when(persistedWorkflowChecker.checkWarnings("wf-view"))
                .thenReturn(List.of(new Issue("gmail_1", "careful", false)));

            String outline = newTools().getWorkflow("wf-view", WorkflowView.OUTLINE, null, toolContext)
                .outline();

            assertThat(outline).contains("task  slack_1  slack/v1/send  ! bad")
                .contains("task  gmail_1  gmail/v1/send  ? careful");
        }

        @Test
        void testGetWorkflowOutlineSaysItIsNotCheckedWithoutAnEnvironment() {
            when(persistedWorkflowCheckerProvider.getIfAvailable()).thenReturn(persistedWorkflowChecker);
            when(persistedWorkflowChecker.check("wf-view"))
                .thenThrow(new UnknownEnvironmentException("environment is required"));

            String outline = newTools().getWorkflow("wf-view", WorkflowView.OUTLINE, null, toolContext)
                .outline();

            assertThat(outline).startsWith("version 3 | label \"Flow\"\ntrigger  trigger_1")
                .endsWith("\nnot checked for errors: no environment is set, call checkWorkflow with an environment");
        }
    }

    @Nested
    class GetWorkflowOfAnAgentTest {

        private static final String AGENT_DEFINITION = """
            {"label": "Support", "tasks": [{"name": "aiAgent_1", "type": "aiAgent/v1/streamChat", "clusterElements": {
                "tools": [
                    {"name": "aiAgentUtils_1", "type": "aiAgentUtils/v1/approvalToolGate", "parameters": {
                        "name": "approval", "approvalExpiresIn": 4@GATE@}, "clusterElements": {
                            "tools": [{"name": "stripe_1", "type": "stripe/v1/createRefund", "parameters": {
                                "respondents": "kept"}}],
                            "approvalChannels": [{"name": "chat_1", "type": "chat/v1/chat", "parameters": {}}]}},
                    {"name": "approval_1", "type": "approval/v1/requestApproval", "parameters": {@APPROVAL@}}]}}]}""";

        private static final String RESPONDENTS = """
            "respondents": [{"place": "BYTECHEF", "id": "ana@example.com", "name": "Ana Example"}]""";

        private static final String AGENT_DEFINITION_WITH_RESPONDENTS = createAgentDefinition(
            ", " + RESPONDENTS, RESPONDENTS);
        private static final String AGENT_DEFINITION_WITHOUT_RESPONDENTS = createAgentDefinition("", "");

        @Test
        void testGetWorkflowOfAnAgentHidesTheRespondents() {
            mockWorkflow(AGENT_DEFINITION_WITH_RESPONDENTS, ProjectWorkflowType.AI_AGENT);

            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-agent", null, null, toolContext);

            assertThat(JsonUtils.readMap(workflowInfo.definition()))
                .isEqualTo(JsonUtils.readMap(AGENT_DEFINITION_WITHOUT_RESPONDENTS));

            WorkflowInfo nodesWorkflowInfo = newTools().getWorkflow(
                "wf-agent", null, List.of("aiAgent_1"), toolContext);

            assertThat(nodesWorkflowInfo.nodes()).containsOnlyKeys("aiAgent_1");

            WorkflowInfo outlineWorkflowInfo = newTools().getWorkflow(
                "wf-agent", WorkflowView.OUTLINE, null, toolContext);

            for (WorkflowInfo curWorkflowInfo : List.of(workflowInfo, nodesWorkflowInfo, outlineWorkflowInfo)) {
                assertThat(JsonUtils.write(curWorkflowInfo)).doesNotContain("ana@example.com", "Ana Example");
            }
        }

        @Test
        void testGetWorkflowOfAnAgentWithoutRespondentsIsUnchanged() {
            mockWorkflow(AGENT_DEFINITION_WITHOUT_RESPONDENTS, ProjectWorkflowType.AI_AGENT);

            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-agent", null, null, toolContext);

            assertThat(workflowInfo.definition()).isSameAs(AGENT_DEFINITION_WITHOUT_RESPONDENTS);
        }

        @Test
        void testGetWorkflowOfAnAgentKeepsAToolInputNamedRespondents() {
            mockWorkflow(AGENT_DEFINITION_WITH_RESPONDENTS, ProjectWorkflowType.AI_AGENT);

            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-agent", null, null, toolContext);

            assertThat(workflowInfo.definition()).containsOnlyOnce("respondents")
                .contains("kept");
        }

        @Test
        void testGetWorkflowOfAnotherWorkflowKeepsItsRespondents() {
            mockWorkflow(AGENT_DEFINITION_WITH_RESPONDENTS, ProjectWorkflowType.WORKFLOW);

            WorkflowInfo workflowInfo = newTools().getWorkflow("wf-agent", null, null, toolContext);

            assertThat(workflowInfo.definition()).isSameAs(AGENT_DEFINITION_WITH_RESPONDENTS);
        }

        private static String createAgentDefinition(String gateRespondents, String approvalRespondents) {
            String agentDefinition = AGENT_DEFINITION.replace("@GATE@", gateRespondents);

            return agentDefinition.replace("@APPROVAL@", approvalRespondents);
        }

        private void mockWorkflow(String definition, ProjectWorkflowType projectWorkflowType) {
            ProjectWorkflowDTO projectWorkflowDTO = buildDtoWithDefinition("wf-agent", definition, 1);

            when(projectWorkflowDTO.getProjectWorkflowType()).thenReturn(projectWorkflowType);
            when(projectWorkflowFacade.getProjectWorkflow("wf-agent")).thenReturn(projectWorkflowDTO);
        }
    }

    @Nested
    class ScopedProjectTest {

        private static final long OWN_PROJECT_ID = 1114L;
        private static final String OWN_WORKFLOW_ID = "own-workflow";
        private static final long VENDOR_PROJECT_ID = 7L;
        private static final String VENDOR_WORKFLOW_ID = "vendor-workflow";

        @Test
        void testScopedRunCannotUpdateAWorkflowOfAnotherProject() {
            stubWorkflowProject(VENDOR_WORKFLOW_ID, VENDOR_PROJECT_ID);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.updateWorkflow(VENDOR_WORKFLOW_ID, DEFINITION, 1, null, null, scopedToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("was not found in this chat's project");

            verify(projectWorkflowFacade, never()).applyWorkflow(any(), any(), anyInt(), any(), anyLong(), any());
        }

        @Test
        void testScopedRunCanUpdateAWorkflowOfItsOwnProject() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            stubApply(OWN_WORKFLOW_ID, 1L, 1);

            WorkflowSaveInfo workflowSaveInfo =
                newTools().updateWorkflow(OWN_WORKFLOW_ID, DEFINITION, 1, null, null, scopedToolContext());

            assertThat(workflowSaveInfo.version()).isEqualTo(2);
        }

        @Test
        void testScopedRunCannotReadOrDeleteAWorkflowOfAnotherProject() {
            stubWorkflowProject(VENDOR_WORKFLOW_ID, VENDOR_PROJECT_ID);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.getWorkflow(VENDOR_WORKFLOW_ID, null, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("was not found in this chat's project");
            assertThatCode(() -> tools.deleteWorkflow(VENDOR_WORKFLOW_ID, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("was not found in this chat's project");
            assertThatCode(
                () -> tools.saveWorkflowTestConnection(VENDOR_WORKFLOW_ID, "slack_1", "slack", 1L, scopedToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("was not found in this chat's project");

            verify(projectWorkflowFacade, never()).getProjectWorkflow(VENDOR_WORKFLOW_ID);
            verify(projectWorkflowFacade, never()).deleteWorkflow(any());
        }

        @Test
        void testScopedRunCanReadListAndDeleteInItsOwnProject() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            when(projectWorkflowFacade.getProjectWorkflow(OWN_WORKFLOW_ID))
                .thenReturn(buildDto(OWN_WORKFLOW_ID, 1L, 1));
            when(projectWorkflowFacade.getProjectWorkflows(OWN_PROJECT_ID))
                .thenReturn(List.of(buildDto(OWN_WORKFLOW_ID, 1L, 1)));

            ProjectWorkflowTools tools = newTools();

            assertThat(tools.getWorkflow(OWN_WORKFLOW_ID, null, null, scopedToolContext())
                .version()).isEqualTo(1);
            assertThat(tools.listWorkflows(OWN_PROJECT_ID, null, scopedToolContext())).hasSize(1);

            tools.deleteWorkflow(OWN_WORKFLOW_ID, scopedToolContext());

            verify(projectWorkflowFacade).deleteWorkflow(any());
        }

        @Test
        void testScopedRunCannotCheckAWorkflowOfAnotherProject() {
            stubWorkflowProject(VENDOR_WORKFLOW_ID, VENDOR_PROJECT_ID);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.checkWorkflow(VENDOR_WORKFLOW_ID, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("was not found in this chat's project");

            verify(persistedWorkflowChecker, never()).check(any());
        }

        @Test
        void testScopedRunTreatsAnUnknownWorkflowAsNotFound() {
            when(projectWorkflowService.getWorkflowProjectWorkflow("missing"))
                .thenThrow(new IllegalArgumentException("not found"));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.updateWorkflow("missing", DEFINITION, 1, null, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("was not found in this chat's project");
        }

        @Test
        void testScopedRunCannotListOrCreateInAnotherProject() {
            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.listWorkflows(VENDOR_PROJECT_ID, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.OUT_OF_SCOPE_MESSAGE);
            assertThatCode(() -> tools.createProjectWorkflow(VENDOR_PROJECT_ID, DEFINITION, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.OUT_OF_SCOPE_MESSAGE);

            verify(projectWorkflowFacade, never()).getProjectWorkflows(anyLong());
            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), any());
        }

        @Test
        void testScopedRunSearchesOnlyItsOwnProject() {
            when(projectWorkflowFacade.getProjectWorkflows(OWN_PROJECT_ID)).thenReturn(List.of());

            newTools().searchWorkflows("standup", null, WORKSPACE_ID, scopedToolContext());

            verify(projectWorkflowFacade).getProjectWorkflows(OWN_PROJECT_ID);
            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testScopedRunCannotSearchAnotherProject() {
            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.searchWorkflows("standup", VENDOR_PROJECT_ID, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.OUT_OF_SCOPE_MESSAGE);
        }

        @Test
        void testScopedRunCannotBindAConnectionTheUserIsNotEntitledTo() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            ToolContext toolContext = scopedToolContext();

            when(scopedConnectionGuard.fetchDenialMessage(null, 900L, toolContext))
                .thenReturn(ScopedConnectionGuard.NOT_ENTITLED_MESSAGE);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowTestConnection(OWN_WORKFLOW_ID, "slack_1", "slack", 900L, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(ScopedConnectionGuard.NOT_ENTITLED_MESSAGE);

            verify(projectWorkflowFacade, never()).saveWorkflowTestConnection(any(), any(), any(), anyLong(),
                anyLong());
            verify(workspaceConnectionFacade, never()).getConnections(anyLong(), any(), any(), any(), any());
        }

        @Test
        void testScopedRunBindsAConnectionTheUserIsEntitledToWithoutTheWorkspaceCheck() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            ToolContext toolContext = scopedToolContext();

            newTools().saveWorkflowTestConnection(OWN_WORKFLOW_ID, "slack_1", "slack", 42L, toolContext);

            verify(scopedConnectionGuard).fetchDenialMessage(null, 42L, toolContext);
            verify(projectWorkflowFacade).saveWorkflowTestConnection(OWN_WORKFLOW_ID, "slack_1", "slack", 42L, 0L);
            verify(workspaceConnectionFacade, never()).getConnections(anyLong(), any(), any(), any(), any());
        }

        @Test
        void testScopedRunBindsTheConnectionPastTheAutomationPermissionCheck() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            List<Boolean> skipChecksDuringSave = new ArrayList<>();

            doAnswer(invocation -> skipChecksDuringSave.add(AutomationAuthorizationContext.isSkipChecks()))
                .when(projectWorkflowFacade)
                .saveWorkflowTestConnection(OWN_WORKFLOW_ID, "slack_1", "slack", 42L, 0L);

            newTools().saveWorkflowTestConnection(OWN_WORKFLOW_ID, "slack_1", "slack", 42L, scopedToolContext());

            assertThat(skipChecksDuringSave).containsExactly(true);
            assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
        }

        @Test
        void testScopedRunSavesTheSampleOutputPastTheAutomationPermissionCheck() {
            stubWorkflowProject(OWN_WORKFLOW_ID, OWN_PROJECT_ID);

            List<Boolean> skipChecksDuringSave = new ArrayList<>();

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(
                OWN_WORKFLOW_ID, "trigger_1", Map.of("name", "Ann"), 0L))
                    .thenAnswer(invocation -> {
                        skipChecksDuringSave.add(AutomationAuthorizationContext.isSkipChecks());

                        return new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED);
                    });

            newTools().saveWorkflowNodeSampleOutput(
                OWN_WORKFLOW_ID, "trigger_1", "{\"name\": \"Ann\"}", scopedToolContext());

            assertThat(skipChecksDuringSave).containsExactly(true);
            assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
        }

        @Test
        void testUnscopedRunIsNotRestrictedByTheGuard() {
            stubApply(VENDOR_WORKFLOW_ID, 501L, 1);

            newTools().updateWorkflow(VENDOR_WORKFLOW_ID, DEFINITION, 1, null, null, new ToolContext(Map.of()));

            verify(projectWorkflowFacade).applyWorkflow(VENDOR_WORKFLOW_ID, DEFINITION, 1, null, 0L, null);
            verify(projectOwnershipService).getOwnedProjectIds(any(), any());
        }

        private ToolContext scopedToolContext() {
            Map<String, Object> context = new HashMap<>(
                AgentToolInvocationContext.builder()
                    .environmentId(0L)
                    .tenantId("000001")
                    .authentication(new UsernamePasswordAuthenticationToken("1234567890", null, List.of()))
                    .build()
                    .toToolContext());

            context.put(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID);

            return new ToolContext(context);
        }

        private void stubWorkflowProject(String workflowId, long projectId) {
            when(projectWorkflowService.getWorkflowProjectWorkflow(workflowId))
                .thenReturn(buildProjectWorkflow(1L, projectId, workflowId));
        }
    }

    @Nested
    class AllowedComponentNamesTest {

        private static final long OWN_PROJECT_ID = 1114L;
        private static final String OWN_WORKFLOW_ID = "own-workflow";

        @Test
        void testUpdateWorkflowReportsTheComponentsTheFacadeRefuses() {
            stubOwnWorkflowProject();

            String notAllowedMessage =
                "This chat can't use salesforce: it isn't one of the integrations available to this user.";

            when(projectWorkflowFacade.applyWorkflow(
                eq(OWN_WORKFLOW_ID), eq(DEFINITION), eq(1), isNull(), anyLong(), eq(Set.of("slack"))))
                    .thenThrow(
                        new WorkflowApplyException(
                            WorkflowApplyException.Reason.DISALLOWED_COMPONENTS, notAllowedMessage,
                            List.of("salesforce")));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.updateWorkflow(OWN_WORKFLOW_ID, DEFINITION, 1, null, null, allowListToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(notAllowedMessage);

            verifyNoInteractions(componentDefinitionFacade);
        }

        @Test
        void testCreateProjectWorkflowRejectsATaskNestedInATaskDispatcher() {
            stubComponentDefinitions(Map.of("salesforce", true));

            String definition = """
                {
                    "label": "Flow",
                    "tasks": [
                        {
                            "name": "condition_1",
                            "type": "condition/v1",
                            "parameters": {
                                "caseTrue": [
                                    {
                                        "name": "loop_1",
                                        "type": "loop/v1",
                                        "parameters": {
                                            "iteratee": [
                                                {"name": "salesforce_1", "type": "salesforce/v1/createRecord"}
                                            ]
                                        }
                                    }
                                ],
                                "caseFalse": []
                            }
                        }
                    ]
                }""";

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.createProjectWorkflow(OWN_PROJECT_ID, definition, allowListToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("This chat can't use salesforce");

            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), anyString());
        }

        @Test
        void testCreateProjectWorkflowRejectsAClusterElementOutsideTheAllowList() {
            stubComponentDefinitions(Map.of("aiAgent", false, "openAi", true, "hubspot", true));

            String definition = """
                {
                    "label": "Flow",
                    "tasks": [
                        {
                            "name": "aiAgent_1",
                            "type": "aiAgent/v1/chat",
                            "clusterElements": {
                                "model": {"name": "openAi_1", "type": "openAi/v1/model"},
                                "tools": [{"name": "hubspot_1", "type": "hubspot/v1/createContact"}]
                            }
                        }
                    ]
                }""";

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.createProjectWorkflow(OWN_PROJECT_ID, definition, allowListToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(
                    "This chat can't use openAi, hubspot: they aren't among the integrations available to this user.");

            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), anyString());
        }

        @Test
        void testCreateProjectWorkflowAcceptsTaskDispatchersAndConnectionFreeComponents() {
            stubComponentDefinitions(Map.of("logger", false));

            String definition = """
                {
                    "label": "Flow",
                    "tasks": [
                        {
                            "name": "condition_1",
                            "type": "condition/v1",
                            "parameters": {
                                "caseTrue": [
                                    {"name": "slack_1", "type": "slack/v1/sendMessage"},
                                    {"name": "logger_1", "type": "logger/v1/info"}
                                ]
                            }
                        },
                        {"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": []}}
                    ]
                }""";

            when(projectWorkflowFacade.addWorkflow(OWN_PROJECT_ID, definition))
                .thenReturn(buildProjectWorkflow(1L, OWN_PROJECT_ID, OWN_WORKFLOW_ID));

            newTools().createProjectWorkflow(OWN_PROJECT_ID, definition, allowListToolContext());

            verify(projectWorkflowFacade).addWorkflow(OWN_PROJECT_ID, definition);
        }

        @Test
        void testUpdateWorkflowWithoutTheAllowListIsUnaffected() {
            stubOwnWorkflowProject();

            String definition = """
                {"label": "Flow", "tasks": [{"name": "salesforce_1", "type": "salesforce/v1/createRecord"}]}""";

            when(projectWorkflowFacade.applyWorkflow(OWN_WORKFLOW_ID, definition, 1, null, 0L, null))
                .thenReturn(new WorkflowApplyResultDTO(buildDto(OWN_WORKFLOW_ID, 1L, 2), List.of()));

            newTools().updateWorkflow(OWN_WORKFLOW_ID, definition, 1, null, null, scopedToolContext(null));

            verify(projectWorkflowFacade).applyWorkflow(OWN_WORKFLOW_ID, definition, 1, null, 0L, null);
            verifyNoInteractions(componentDefinitionFacade);
        }

        @Test
        void testCreateProjectWorkflowRejectsAComponentOutsideTheAllowList() {
            stubComponentDefinitions(Map.of("salesforce", true));

            String definition = """
                {"label": "Flow", "tasks": [{"name": "salesforce_1", "type": "salesforce/v1/createRecord"}]}""";

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.createProjectWorkflow(OWN_PROJECT_ID, definition, allowListToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("This chat can't use salesforce");

            verify(projectWorkflowFacade, never()).addWorkflow(anyLong(), anyString());
        }

        @Test
        void testUpdateWorkflowRejectsAnOperationThatLeavesADisallowedComponent() {
            stubOwnWorkflowProject();
            stubComponentDefinitions(Map.of("salesforce", true));

            String edited = """
                {"label": "Flow", "tasks": [{"name": "salesforce_1", "type": "salesforce/v1/createRecord"}]}""";
            ProjectWorkflowDTO projectWorkflowDTO = buildDtoWithDefinition(OWN_WORKFLOW_ID, DEFINITION, 1);
            WorkflowEditFacade workflowEditFacade = mock(WorkflowEditFacade.class);
            List<WorkflowOperationInput> operations = List.of(
                new WorkflowOperationInput(
                    WorkflowOperationType.SET_PARAMETERS, "salesforce_1", Map.of("name", "Ann"), null, null, null, null,
                    null));

            when(projectWorkflowFacade.getProjectWorkflow(OWN_WORKFLOW_ID)).thenReturn(projectWorkflowDTO);
            when(workflowEditFacadeProvider.getIfAvailable()).thenReturn(workflowEditFacade);
            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(
                    new WorkflowEditResult(edited, true, List.of(), List.of("salesforce_1"), List.of(), List.of()));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.updateWorkflow(OWN_WORKFLOW_ID, null, 1, operations, null, allowListToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("This chat can't use salesforce");

            verify(projectWorkflowFacade, never()).applyWorkflow(any(), any(), anyInt(), any(), anyLong(), any());
        }

        private ToolContext allowListToolContext() {
            return scopedToolContext(Set.of("slack"));
        }

        private ToolContext scopedToolContext(Set<String> allowedComponentNames) {
            Map<String, Object> context = new HashMap<>(
                AgentToolInvocationContext.builder()
                    .environmentId(0L)
                    .tenantId("000001")
                    .authentication(new UsernamePasswordAuthenticationToken("1234567890", null, List.of()))
                    .build()
                    .toToolContext());

            context.put(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID);

            if (allowedComponentNames != null) {
                context.put(
                    AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, allowedComponentNames);
            }

            return new ToolContext(context);
        }

        private void stubComponentDefinitions(Map<String, Boolean> connectionRequiredByComponentName) {
            Map<String, ComponentDefinition> componentDefinitions = new HashMap<>();

            connectionRequiredByComponentName.forEach((componentName, connectionRequired) -> {
                ComponentDefinition componentDefinition = mock(
                    ComponentDefinition.class, withSettings().strictness(Strictness.LENIENT));

                when(componentDefinition.isConnectionRequired()).thenReturn(connectionRequired);

                componentDefinitions.put(componentName, componentDefinition);
            });

            when(componentDefinitionFacade.fetchComponentDefinition(anyString(), isNull()))
                .thenAnswer(invocation -> Optional.ofNullable(componentDefinitions.get(invocation.getArgument(0))));
        }

        private void stubOwnWorkflowProject() {
            when(projectWorkflowService.getWorkflowProjectWorkflow(OWN_WORKFLOW_ID))
                .thenReturn(buildProjectWorkflow(1L, OWN_PROJECT_ID, OWN_WORKFLOW_ID));
        }
    }

    @Nested
    class ListWorkflowsTest {

        @Test
        void testListWorkflowsReturnsNoDefinition() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(
                List.of(buildDto("wf-1", "Send welcome email", null)));

            List<WorkflowSummaryInfo> result = newTools().listWorkflows(10L, null, toolContext);

            assertThat(JsonUtils.write(result)).doesNotContain("\"definition\"")
                .contains("\"project_workflow_id\"", "\"created_date\"", "\"last_modified_date\"");
            assertThat(result).extracting(WorkflowSummaryInfo::projectWorkflowId)
                .containsExactly(1L);
        }

        @Test
        void testListAndSearchDescriptionsPointToGetWorkflow() {
            Map<String, String> descriptions = Arrays.stream(ToolCallbacks.from(newTools()))
                .collect(Collectors.toMap(
                    toolCallback -> toolCallback.getToolDefinition()
                        .name(),
                    toolCallback -> toolCallback.getToolDefinition()
                        .description()));

            assertThat(descriptions.get("listWorkflows"))
                .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
            assertThat(descriptions.get("searchWorkflows"))
                .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
        }

        @Test
        void testListWorkflowsWithoutAQueryListsEveryWorkflowOfTheProject() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(
                List.of(buildDto("wf-1", "Send welcome email", null), buildDto("wf-2", "Sync contacts", null)));

            List<WorkflowSummaryInfo> result = newTools().listWorkflows(10L, null, toolContext);

            assertThat(result).extracting(WorkflowSummaryInfo::name)
                .containsExactly("Send welcome email", "Sync contacts");
        }

        @Test
        void testListWorkflowsWithAQueryReturnsOnlyWorkflowsMatchingNameOrDescription() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(
                List.of(
                    buildDto("wf-1", "Send welcome email", null), buildDto("wf-2", "Sync contacts", null),
                    buildDto("wf-3", "Nightly job", "Emails the daily digest")));

            List<WorkflowSummaryInfo> result = newTools().listWorkflows(10L, " EMAIL ", toolContext);

            assertThat(result).extracting(WorkflowSummaryInfo::name)
                .containsExactly("Send welcome email", "Nightly job");
        }

        @Test
        void testListWorkflowsWithABlankQueryListsEveryWorkflowOfTheProject() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(
                List.of(buildDto("wf-1", "Send welcome email", null), buildDto("wf-2", "Sync contacts", null)));

            assertThat(newTools().listWorkflows(10L, "  ", toolContext)).hasSize(2);
        }
    }

    @Nested
    class SearchWorkflowsTest {

        @Test
        void testSearchWorkflowsReturnsNoDefinition() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(List.of(buildDto("wf-1", 1L, 1)));

            List<WorkflowSummaryInfo> result = newTools().searchWorkflows("flow", 10L, null, toolContext);

            assertThat(JsonUtils.write(result)).doesNotContain("\"definition\"");
            assertThat(result).singleElement()
                .satisfies(workflowSummaryInfo -> {
                    assertThat(workflowSummaryInfo.projectWorkflowId()).isEqualTo(1L);
                    assertThat(workflowSummaryInfo.version()).isEqualTo(1);
                });
        }

        @Test
        void testSearchWorkflowsSearchesTheContextWorkspaceWhenNoProjectIsGiven() {
            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, WORKSPACE_ID));
            when(projectFacade.getWorkspaceProjectWorkflows(WORKSPACE_ID)).thenReturn(List.of(buildDto("wf-1", 1L, 1)));

            List<WorkflowSummaryInfo> result = newTools().searchWorkflows("flow", null, null, toolContext);

            assertThat(result).hasSize(1);
        }

        @Test
        void testSearchWorkflowsSearchesTheGivenProject() {
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(List.of(buildDto("wf-1", 1L, 1)));

            List<WorkflowSummaryInfo> result = newTools().searchWorkflows("flow", 10L, null, toolContext);

            assertThat(result).hasSize(1);

            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testSearchWorkflowsSearchesAGivenProjectTheCallerCanView() {
            PermissionService permissionService = mock(PermissionService.class);

            when(permissionService.hasWorkspaceScopeForProject(10L, ScopedProjectGuard.WORKFLOW_VIEW))
                .thenReturn(true);
            when(projectWorkflowFacade.getProjectWorkflows(10L)).thenReturn(List.of(buildDto("wf-1", 1L, 1)));

            List<WorkflowSummaryInfo> result =
                newToolsCheckedBy(permissionService).searchWorkflows("flow", 10L, null, toolContext);

            assertThat(result).hasSize(1);
        }

        @Test
        void testSearchWorkflowsRejectsAGivenProjectTheCallerCannotView() {
            PermissionService permissionService = mock(PermissionService.class);

            when(permissionService.hasWorkspaceScopeForProject(10L, ScopedProjectGuard.WORKFLOW_VIEW))
                .thenReturn(false);

            ProjectWorkflowTools tools = newToolsCheckedBy(permissionService);

            assertThatCode(() -> tools.searchWorkflows("flow", 10L, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Project 10 was not found or you do not have access to it.");

            verify(projectWorkflowFacade, never()).getProjectWorkflows(anyLong());
            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testSearchWorkflowsRequiresAProjectOrAWorkspace() {
            when(toolContext.getContext()).thenReturn(Map.of());

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.searchWorkflows("flow", null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("listWorkspaces");

            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testSearchWorkflowsRejectsAWorkspaceTheCallerCannotAccess() {
            when(toolContext.getContext()).thenReturn(Map.of());
            when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(WORKSPACE_ID, "Workspace")));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.searchWorkflows("flow", null, 99L, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Workspace 99 is not accessible to the caller.");

            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testSearchWorkflowsRejectsAWorkspaceOtherThanTheChatWorkspace() {
            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, WORKSPACE_ID));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.searchWorkflows("flow", null, 99L, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("this conversation is scoped to");

            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }
    }

    @Nested
    class CheckWorkflowTest {

        @Test
        void testCheckWorkflowReturnsTheEditorIssues() {
            List<Issue> issues = List.of(new Issue("googleMail_1", "Connection is required", true));
            List<Issue> warnings = List.of(new Issue("send_1", "Property 'python_1.goal' might not exist", false));

            when(persistedWorkflowCheckerProvider.getIfAvailable()).thenReturn(persistedWorkflowChecker);
            when(persistedWorkflowChecker.check("wf-1")).thenReturn(issues);
            when(persistedWorkflowChecker.checkWarnings("wf-1")).thenReturn(warnings);

            WorkflowCheck workflowCheck = newTools().checkWorkflow("wf-1", toolContext);

            assertThat(workflowCheck.workflowId()).isEqualTo("wf-1");
            assertThat(workflowCheck.issues()).isEqualTo(issues);
            assertThat(workflowCheck.warnings()).isEqualTo(warnings);
        }

        @Test
        void testCheckWorkflowReportsThatCheckingIsUnavailableWithoutAChecker() {
            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.checkWorkflow("wf-1", toolContext))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Workflow checking is unavailable");
        }
    }

    @Nested
    class SaveWorkflowTestConnectionTest {

        @Test
        void testSaveWorkflowTestConnectionDelegatesToFacadeWithAutomationToolEnvironment() {
            mockWorkflowWorkspace("wf-uuid-1", 7L, WORKSPACE_ID);

            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L));

            mockConnections(WORKSPACE_ID, 2L, 1107L);

            ProjectWorkflowTools tools = newTools();

            String result = tools.saveWorkflowTestConnection(
                "wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, toolContext);

            verify(projectWorkflowFacade)
                .saveWorkflowTestConnection("wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, 2L);
            assertThat(result).contains("1107", "sendChannelMessage_1");
        }

        @Test
        void testSaveWorkflowTestConnectionFallsBackToAgentToolEnvironmentKey() {
            mockWorkflowWorkspace("wf-uuid-1", 7L, WORKSPACE_ID);

            when(toolContext.getContext()).thenReturn(Map.of("bytechef.agentTool.environmentId", 1L));

            mockConnections(WORKSPACE_ID, 1L, 1107L);

            ProjectWorkflowTools tools = newTools();

            tools.saveWorkflowTestConnection("wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, toolContext);

            verify(projectWorkflowFacade)
                .saveWorkflowTestConnection("wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, 1L);
        }

        @Test
        void testSaveWorkflowTestConnectionFailsWhenNoEnvironmentIsResolvable() {
            when(toolContext.getContext()).thenReturn(Map.of());

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowTestConnection(
                    "wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, toolContext))
                        .isInstanceOf(ExecutionException.class);

            verify(projectWorkflowFacade, never())
                .saveWorkflowTestConnection(any(), any(), any(), anyLong(), anyLong());
        }

        @Test
        void testSaveWorkflowTestConnectionRejectsAConnectionOutsideTheWorkflowWorkspace() {
            mockWorkflowWorkspace("wf-uuid-1", 7L, WORKSPACE_ID);

            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L));

            mockConnections(WORKSPACE_ID, 2L, 5L);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowTestConnection(
                    "wf-uuid-1", "sendChannelMessage_1", "slack", 1107L, toolContext))
                        .isInstanceOf(ExecutionException.class)
                        .hasMessageContaining("Connection 1107 not found");

            verify(projectWorkflowFacade, never())
                .saveWorkflowTestConnection(any(), any(), any(), anyLong(), anyLong());
        }
    }

    @Nested
    class SaveWorkflowNodeSampleOutputTest {

        private static final String SAMPLE_OUTPUT = "{\"body\": {\"name\": \"Ann\"}}";

        @Mock
        private WorkflowValidatorFacade workflowValidatorFacade;

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesWithoutEnvironment() {
            when(toolContext.getContext()).thenReturn(Map.of());

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("nothing was written");

            verify(projectWorkflowFacade, never()).saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong());
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesInvalidJson() {
            mockEnvironment(2L);

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", "{name", toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("not valid JSON");

            verify(projectWorkflowFacade, never()).saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong());
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesEmptySample() {
            mockEnvironment(2L);

            ProjectWorkflowTools tools = newTools();

            for (String emptySampleOutput : List.of("{}", "[]", "null", "\"\"")) {
                assertThatCode(
                    () -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", emptySampleOutput, toolContext))
                        .isInstanceOf(ExecutionException.class)
                        .hasMessageContaining("is empty");
            }

            verify(projectWorkflowFacade, never()).saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong());
        }

        @Test
        void testSaveWorkflowNodeSampleOutputAcceptsJsonArray() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput("wf-uuid-1", "script_1", List.of(1, 2), 2L))
                .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED));

            newTools().saveWorkflowNodeSampleOutput("wf-uuid-1", "script_1", "[1, 2]", toolContext);

            verify(projectWorkflowFacade).saveWorkflowNodeSampleOutput("wf-uuid-1", "script_1", List.of(1, 2), 2L);
        }

        @Test
        void testSaveWorkflowNodeSampleOutputSaved() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(
                "wf-uuid-1", "trigger_1", Map.of("body", Map.of("name", "Ann")), 2L))
                    .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED));
            when(workflowValidatorFacade.validateWorkflowById("wf-uuid-1", 2L))
                .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of("e1"), List.of("w1")));

            String result = newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade)
                .saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext);

            assertThat(result).contains("trigger_1", "first test run", "- e1", "- w1");

            verify(workflowValidatorFacade).validateWorkflowById("wf-uuid-1", 2L);
        }

        @Test
        void testSaveWorkflowNodeSampleOutputReportsNoRemainingIssues() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED));
            when(workflowValidatorFacade.validateWorkflowById("wf-uuid-1", 2L))
                .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of()));

            String result = newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade)
                .saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext);

            assertThat(result).contains("no remaining validation issues");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputReportsReplacedOutput() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.REPLACED_EXISTING_OUTPUT));

            String result = newTools().saveWorkflowNodeSampleOutput(
                "wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext);

            assertThat(result).contains("in place of the output it already had", "was replaced");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputListsSchemaMismatches() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenReturn(
                    new SampleOutputSaveResult(
                        SampleOutputSaveStatus.SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA,
                        List.of("field 'rows' is not in the output schema", "required field 'id' is missing")));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "oracle_1", SAMPLE_OUTPUT, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("nothing was written")
                    .hasMessageContaining("- field 'rows' is not in the output schema")
                    .hasMessageContaining("- required field 'id' is missing");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesOutputFunction() {
            assertRefused(SampleOutputSaveStatus.OUTPUT_FUNCTION_DEFINED, "saveWorkflowTestConnection");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesUnsupportedNode() {
            assertRefused(SampleOutputSaveStatus.UNSUPPORTED_NODE, "flow control task");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesUnknownNode() {
            assertRefused(SampleOutputSaveStatus.NODE_NOT_FOUND, "not of a cluster element");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputRefusesNodeWithoutOutput() {
            assertRefused(SampleOutputSaveStatus.OUTPUT_NOT_DEFINED, "returns no output");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputReportsAFailedOperationLookup() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenThrow(
                    new IllegalArgumentException("The component 'httpClient' does not contain the 'gett' action."));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(() -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "http_1", SAMPLE_OUTPUT, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Failed to save the sample output")
                .hasMessageNotContaining("cluster element");
        }

        @Test
        void testSaveWorkflowNodeSampleOutputReportsTheSaveWhenValidationFails() {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED));
            when(workflowValidatorFacade.validateWorkflowById("wf-uuid-1", 2L))
                .thenThrow(new IllegalStateException("validator down"));

            String result = newTools(mock(ToolArtifactRecorder.class), workflowValidatorFacade)
                .saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext);

            assertThat(result).contains("Saved a sample output", "could not be validated afterwards");
        }

        private void assertRefused(SampleOutputSaveStatus sampleOutputSaveStatus, String expectedMessagePart) {
            mockEnvironment(2L);

            when(projectWorkflowFacade.saveWorkflowNodeSampleOutput(any(), any(), any(), anyLong()))
                .thenReturn(new SampleOutputSaveResult(sampleOutputSaveStatus));

            ProjectWorkflowTools tools = newTools();

            assertThatCode(
                () -> tools.saveWorkflowNodeSampleOutput("wf-uuid-1", "trigger_1", SAMPLE_OUTPUT, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("nothing was written")
                    .hasMessageContaining(expectedMessagePart);
        }

        private void mockEnvironment(long environmentId) {
            when(toolContext.getContext())
                .thenReturn(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId));
        }
    }

    @Nested
    class UpdateWorkflowWithOperationsTest {

        private static final String EDITED = """
            {"label": "My Flow", "triggers": [], "tasks": [{"name": "slack_1"}]}""";

        private static final List<WorkflowOperationInput> OPERATIONS = List.of(
            new WorkflowOperationInput(
                WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null, null, null, null, null));

        @Mock
        private ToolArtifactRecorder toolArtifactRecorder;

        @Mock
        private WorkflowEditFacade workflowEditFacade;

        @Mock
        private WorkflowValidatorFacade workflowValidatorFacade;

        @BeforeEach
        void beforeEach() {
            EnvironmentContext.set(Environment.DEVELOPMENT);

            ProjectWorkflowDTO projectWorkflowDTO = buildDtoWithDefinition("wf-uuid-2", DEFINITION, 3);

            lenient().when(workflowEditFacadeProvider.getIfAvailable())
                .thenReturn(workflowEditFacade);
            lenient().when(projectWorkflowFacade.getProjectWorkflow("wf-uuid-2"))
                .thenReturn(projectWorkflowDTO);
            lenient().when(projectWorkflowFacade.applyWorkflow("wf-uuid-2", EDITED, 3, null, 0L, null))
                .thenReturn(new WorkflowApplyResultDTO(buildDto("wf-uuid-2", 88L, 4), List.of()));
            lenient().when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(
                    new WorkflowEditResult(
                        EDITED, true, List.of(), List.of("slack_1"), List.of(), List.of("slack_1: 'text' changed")));
            lenient().when(workflowValidatorFacade.validateWorkflow(anyString(), any(), anyLong()))
                .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of()));
        }

        @AfterEach
        void afterEach() {
            EnvironmentContext.clear();
        }

        @Test
        void testUpdateWorkflowSavesTheResultOfTheOperations() {
            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(4);
            assertThat(workflowSaveInfo.changed()).containsExactly("slack_1");
            assertThat(workflowSaveInfo.warnings()).containsExactly("slack_1: 'text' changed");

            verify(workflowEditFacade).applyOperations(
                DEFINITION, List.of(new SetParameters("slack_1", Map.of("text", "Hi"))));
            verify(workflowValidatorFacade).validateWorkflow(eq(EDITED), eq("wf-uuid-2"), anyLong());
            verify(projectWorkflowFacade).applyWorkflow("wf-uuid-2", EDITED, 3, null, 0L, null);
            verify(toolArtifactRecorder).recordWorkflowArtifact(
                eq(toolContext), eq(false), eq("wf-uuid-2"), anyLong(), any(), eq("My Flow"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "", "  "
        })
        void testUpdateWorkflowRefusesNeitherDefinitionNorOperations(String definition) {
            assertRefused("Pass definition or operations", definition, List.of());
            assertRefused("Pass definition or operations", null, null);

            verify(projectWorkflowFacade, never()).getProjectWorkflow(anyString());
        }

        @Test
        void testUpdateWorkflowRefusesBothDefinitionAndOperations() {
            assertRefused("Pass either definition or operations, not both", DEFINITION, OPERATIONS);

            verify(projectWorkflowFacade, never()).getProjectWorkflow(anyString());
        }

        @Test
        void testUpdateWorkflowTreatsABlankDefinitionAsAbsent() {
            assertThat(tools().updateWorkflow("wf-uuid-2", "", 3, OPERATIONS, null, toolContext)
                .version()).isEqualTo(4);
        }

        @Test
        void testUpdateWorkflowChecksAccessBeforeTheArguments() {
            assertThatCode(
                () -> newToolsCheckedBy(mock(PermissionService.class))
                    .updateWorkflow("wf-uuid-2", DEFINITION, 3, OPERATIONS, null, toolContext))
                        .hasMessageNotContaining("not both");
        }

        @Test
        void testUpdateWorkflowReportsAFailedOperation() {
            when(workflowEditFacade.applyOperations(eq(DEFINITION), any())).thenThrow(
                new IllegalArgumentException("operations[1]: node 'slak_1' not found; did you mean 'slack_1'?"));

            assertRefused(
                "Nothing was saved: operations[1]: node 'slak_1' not found; did you mean 'slack_1'?", null,
                OPERATIONS);
        }

        @Test
        void testUpdateWorkflowReportsAnIncompleteOperation() {
            assertRefused(
                "Nothing was saved: operations[0]: SET_PARAMETERS needs values", null,
                List.of(new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, "slack_1", null, null, null,
                    null, null, null)));
        }

        @Test
        void testUpdateWorkflowAsksToReadTheNodesAgainWhenAStalePathHasAnIndex() {
            List<WorkflowOperationInput> workflowOperationInputs = List.of(
                new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, "gmail_1", Map.of("to", "x"), null,
                    null, null, null, null),
                new WorkflowOperationInput(
                    WorkflowOperationType.SET_PARAMETERS, "http_1", Map.of("rows[1].id", 7), null, null, null, null,
                    null),
                new WorkflowOperationInput(
                    WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, List.of("attachments[0]"), null, null,
                    null, null),
                new WorkflowOperationInput(
                    WorkflowOperationType.PUT_TASK, null, null, null, new LinkedHashMap<>(Map.of("type", "a/v1/b")),
                    new WorkflowTaskPositionInput(null, null, "condition_1", "caseTrue", 0, null, null), null, null));

            assertThatCode(
                () -> tools().updateWorkflow("wf-uuid-2", null, 2, workflowOperationInputs, null, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(
                        "Workflow wf-uuid-2 was modified after version 2 was read (current version 3), so nothing " +
                            "was written. Read http_1, slack_1, condition_1 again with getWorkflow and nodeNames before you send "
                            +
                            "the operations with version 3: an index may now mean another " +
                            "item.");

            verifyNothingSaved();
        }

        @Test
        void testUpdateWorkflowRefusesAStaleVersionOfOperations() {
            assertThatCode(() -> tools().updateWorkflow("wf-uuid-2", null, 2, OPERATIONS, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(
                    "Workflow wf-uuid-2 was modified after version 2 was read (current version 3), so nothing was " +
                        "written. Send the same operations again with version 3. If they depend on what changed, " +
                        "read those nodes first with getWorkflow and nodeNames.");

            verify(workflowEditFacade, never()).applyOperations(anyString(), any());
            verifyNothingSaved();
        }

        @Test
        void testUpdateWorkflowReportsValidationErrorsOfOperations() {
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[gmail_1] Field 'to' is required"), List.of()));

            assertThatCode(() -> tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Nothing was saved")
                .hasMessageContaining(
                    "Fix every one of them and send the operations again, together with operations that fix the " +
                        "other nodes. If operations cannot fix an error, send the complete definition instead.")
                .hasMessageContaining("[gmail_1] Field 'to' is required");

            verifyNothingSaved();
        }

        @Test
        void testUpdateWorkflowReportsOnlyTheWarningsOfChangedNodes() {
            String missingConnection = "Missing connection for slack";

            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_2] " + missingConnection), List.of(),
                    List.of(missingConnectionIssue("slack_2"))));
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_1] " + missingConnection, "[slack_2] " + missingConnection),
                    List.of("The workflow has no label"),
                    List.of(missingConnectionIssue("slack_1"), missingConnectionIssue("slack_2"))));

            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(workflowSaveInfo.warnings()).containsExactly(
                "slack_1: 'text' changed", "The workflow has no label", "[slack_1] " + missingConnection);
            assertThat(workflowSaveInfo.otherWarnings()).isEqualTo(1);
        }

        @Test
        void testUpdateWorkflowReportsTheWarningsTheOperationsCauseInOtherNodes() {
            String missingConnection = "Missing connection for slack";

            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_2] " + missingConnection), List.of(),
                    List.of(missingConnectionIssue("slack_2"))));
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_2] " + missingConnection, "[slack_3] " + missingConnection), List.of(),
                    List.of(missingConnectionIssue("slack_2"), missingConnectionIssue("slack_3"))));

            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(workflowSaveInfo.warnings()).containsExactly(
                "slack_1: 'text' changed", "[slack_3] " + missingConnection);
            assertThat(workflowSaveInfo.otherWarnings()).isEqualTo(1);
        }

        @Test
        void testUpdateWorkflowSavesNothingWhenTheEarlierWarningsCannotBeRead() {
            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong()))
                .thenThrow(new IllegalStateException("broken"));
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_2] Missing connection for slack"), List.of(),
                    List.of(missingConnectionIssue("slack_2"))));

            assertThatCode(() -> tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext))
                .isInstanceOf(ExecutionException.class);

            verifyNothingSaved();
        }

        @Test
        void testUpdateWorkflowSavesNothingWhenTheOperationsChangeNothing() {
            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(new WorkflowEditResult(EDITED, false, List.of(), List.of(), List.of(), List.of()));

            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(3);
            assertThat(workflowSaveInfo.changed()).isEmpty();

            verifyNothingSaved();
        }

        @Test
        void testUpdateWorkflowChecksTheKindWhenTheOperationsChangeNothing() {
            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(new WorkflowEditResult(EDITED, false, List.of(), List.of(), List.of(), List.of()));
            when(projectWorkflowFacade.applyWorkflow("wf-uuid-2", EDITED, 3, WorkflowKind.API_ENDPOINT, 0L, null))
                .thenThrow(
                    new WorkflowApplyException(
                        WorkflowApplyException.Reason.KIND, "The workflow is no API endpoint"));

            assertThatCode(
                () -> tools().updateWorkflow(
                    "wf-uuid-2", null, 3, OPERATIONS, WorkflowKind.API_ENDPOINT, toolContext))
                        .isInstanceOf(ExecutionException.class)
                        .hasMessageContaining("The workflow is no API endpoint");
        }

        @Test
        void testUpdateWorkflowRefusesOperationsOnAPublishedWorkflow() {
            doThrow(
                new WorkflowApplyException(
                    WorkflowApplyException.Reason.NOT_DRAFT, "edit the DRAFT workflow wf-draft instead"))
                        .when(projectWorkflowFacade)
                        .checkDraft("wf-uuid-2");

            assertRefused("edit the DRAFT workflow wf-draft instead", null, OPERATIONS);
        }

        @Test
        void testUpdateWorkflowSavesARemoval() {
            String missingConnection = "Missing connection for slack";

            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(
                    new WorkflowEditResult(
                        EDITED, true, List.of(), List.of(), List.of("gmail_1"),
                        List.of("outputs: 'result' uses 'gmail_1'")));
            when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), any(), anyLong()))
                .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of()));
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_1] " + missingConnection), List.of(), List.of(missingConnectionIssue("slack_1"))));

            WorkflowSaveInfo workflowSaveInfo = tools().updateWorkflow(
                "wf-uuid-2", null, 3,
                List.of(
                    new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "gmail_1", null, null, null, null,
                        null, null)),
                null,
                toolContext);

            assertThat(workflowSaveInfo.version()).isEqualTo(4);
            assertThat(workflowSaveInfo.changed()).isEmpty();
            assertThat(workflowSaveInfo.removed()).containsExactly("gmail_1");
            assertThat(workflowSaveInfo.warnings())
                .containsExactly("outputs: 'result' uses 'gmail_1'", "[slack_1] " + missingConnection);

            verify(workflowEditFacade).applyOperations(DEFINITION, List.of(new RemoveNode("gmail_1")));
            verify(projectWorkflowFacade).applyWorkflow("wf-uuid-2", EDITED, 3, null, 0L, null);
        }

        @Test
        void testUpdateWorkflowReportsACreatedNodeWithItsWarnings() {
            String missingConnection = "Missing connection for slack";

            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(
                    new WorkflowEditResult(EDITED, true, List.of("slack_1"), List.of(), List.of(), List.of()));
            when(workflowValidatorFacade.validateWorkflow(eq(EDITED), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[slack_1] " + missingConnection), List.of(), List.of(missingConnectionIssue("slack_1"))));

            Map<String, Object> task = Map.of("type", "slack/v1/send");

            WorkflowSaveInfo workflowSaveInfo = tools().updateWorkflow(
                "wf-uuid-2", null, 3,
                List.of(new WorkflowOperationInput(
                    WorkflowOperationType.PUT_TASK, null, null, null, new LinkedHashMap<>(task), null, null, null)),
                null, toolContext);

            assertThat(workflowSaveInfo.created()).containsExactly("slack_1");
            assertThat(workflowSaveInfo.changed()).isEmpty();
            assertThat(workflowSaveInfo.removed()).isNull();
            assertThat(workflowSaveInfo.warnings()).containsExactly("[slack_1] " + missingConnection);
            assertThat(workflowSaveInfo.otherWarnings()).isZero();

            verify(workflowEditFacade).applyOperations(DEFINITION, List.of(new PutTask(task, null)));
        }

        @Test
        void testUpdateWorkflowSavesWhenModified() {
            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(new WorkflowEditResult(EDITED, true, List.of(), List.of(), List.of(), List.of()));

            assertThat(tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext)
                .version()).isEqualTo(4);
        }

        @Test
        void testParameterOperationsReturnTheSameJsonAsBefore() {
            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(
                JsonUtils.readTree(JsonUtils.write(workflowSaveInfo))
                    .propertyNames()).containsExactlyInAnyOrder(
                        "id", "project_workflow_id", "name", "version", "warnings", "changed", "other_warnings");
        }

        @Test
        void testUpdateWorkflowReportsTheWarningsOfAChangedClusterElement() {
            String missingConnection = "Missing connection for slack";
            String edited = """
                {"label": "My Flow", "tasks": [{"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                    "tools": [{"name": "slack_1", "type": "slack/v1/sendMessage"}]}}]}""";

            when(workflowEditFacade.applyOperations(eq(DEFINITION), any()))
                .thenReturn(new WorkflowEditResult(edited, true, List.of(), List.of("slack_1"), List.of(), List.of()));
            when(projectWorkflowFacade.applyWorkflow("wf-uuid-2", edited, 3, null, 0L, null))
                .thenReturn(new WorkflowApplyResultDTO(buildDto("wf-uuid-2", 88L, 4), List.of()));
            when(workflowValidatorFacade.validateWorkflow(eq(edited), any(), anyLong())).thenReturn(
                new WorkflowValidatorFacade.WorkflowValidationResult(
                    List.of("[aiAgent_1] " + missingConnection, "[slack_1] " + missingConnection), List.of(),
                    List.of(missingConnectionIssue("aiAgent_1"), missingConnectionIssue("slack_1"))));

            WorkflowSaveInfo workflowSaveInfo =
                tools().updateWorkflow("wf-uuid-2", null, 3, OPERATIONS, null, toolContext);

            assertThat(workflowSaveInfo.warnings()).containsExactly(
                "[aiAgent_1] " + missingConnection, "[slack_1] " + missingConnection);
            assertThat(workflowSaveInfo.otherWarnings()).isZero();
            assertThat(workflowSaveInfo.changed()).containsExactly("slack_1");
        }

        @Test
        void testUpdateWorkflowWithoutTheEngineAsksForTheDefinition() {
            when(workflowEditFacadeProvider.getIfAvailable()).thenReturn(null);

            assertRefused("Operations are not available here; send the whole definition", null, OPERATIONS);
        }

        @Test
        void testOperationsSchemaIsOneFlatObject() {
            JsonNode schemaJsonNode = updateWorkflowSchema(tools());

            assertThat(textValues(schemaJsonNode.get("required"))).containsExactlyInAnyOrder("workflowId", "version");

            assertThat(schemaJsonNode.toString()).doesNotContain("anyOf", "$ref");

            JsonNode operationJsonNode = schemaJsonNode.at("/properties/operations/items");

            assertThat(textValues(operationJsonNode.get("required"))).containsExactly("op");
            assertThat(textValues(operationJsonNode.at("/properties/op/enum")))
                .containsExactlyInAnyOrder("SET_PARAMETERS", "DELETE_PARAMETERS", "REMOVE_NODE", "PUT_TASK",
                    "PUT_CLUSTER_ELEMENT");
            assertThat(operationJsonNode.at("/properties/task/type")
                .asString()).isEqualTo("object");
            assertThat(operationJsonNode.at("/properties/element/type")
                .asString()).isEqualTo("object");
            assertThat(operationJsonNode.at("/properties/task/additionalProperties")
                .isBoolean()).isFalse();
            assertThat(
                operationJsonNode.at("/properties/position/properties")
                    .propertyNames()).containsExactlyInAnyOrder(
                        "after", "before", "parent", "slot", "index", "caseKey", "branchIndex");
            assertThat(operationJsonNode.at("/properties/position")
                .has("required")).isFalse();
            assertThat(operationJsonNode.at("/properties/values/type")
                .asString()).isEqualTo("object");
            assertThat(operationJsonNode.at("/properties/values/additionalProperties")
                .isBoolean()).isFalse();
        }

        private void assertRefused(
            String message, @Nullable String definition, @Nullable List<WorkflowOperationInput> operations) {

            assertThatCode(() -> tools().updateWorkflow("wf-uuid-2", definition, 3, operations, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(message);

            verifyNothingSaved();
        }

        private WorkflowValidatorFacade.NodeValidationIssue missingConnectionIssue(String nodeName) {
            return new WorkflowValidatorFacade.NodeValidationIssue(
                nodeName, null, WorkflowValidatorFacade.WorkflowIssueKind.MISSING_CONNECTION,
                WorkflowValidatorFacade.WorkflowIssueSeverity.ERROR, "Missing connection for slack");
        }

        private ProjectWorkflowTools tools() {
            return newTools(toolArtifactRecorder, workflowValidatorFacade);
        }

        private static JsonNode updateWorkflowSchema(Object tools) {
            return Arrays.stream(ToolCallbacks.from(tools))
                .map(ToolCallback::getToolDefinition)
                .filter(toolDefinition -> "updateWorkflow".equals(toolDefinition.name()))
                .map(toolDefinition -> JsonUtils.readTree(toolDefinition.inputSchema()))
                .findFirst()
                .orElseThrow();
        }

        private static List<String> textValues(JsonNode arrayJsonNode) {
            return arrayJsonNode.valueStream()
                .map(JsonNode::asString)
                .toList();
        }

        private void verifyNothingSaved() {
            verify(projectWorkflowFacade, never()).applyWorkflow(any(), any(), anyInt(), any(), anyLong(), any());
            verify(projectWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
        }
    }

    private void mockConnections(long workspaceId, long environmentId, long connectionId) {
        ConnectionDTO connectionDTO = ConnectionDTO.builder()
            .id(connectionId)
            .build();

        when(workspaceConnectionFacade.getConnections(workspaceId, null, null, environmentId, null))
            .thenReturn(List.of(connectionDTO));
    }

    private void mockWorkflowWorkspace(String workflowId, long projectId, long workspaceId) {
        when(projectWorkflowFacade.getWorkflowProjectId(workflowId)).thenReturn(projectId);
        when(projectFacade.getProject(projectId)).thenReturn(
            ProjectDTO.builder()
                .id(projectId)
                .workspaceId(workspaceId)
                .build());
    }

    private ProjectWorkflowTools newTools() {
        return newTools(mock(ToolArtifactRecorder.class));
    }

    @SuppressWarnings("unchecked")
    private ProjectWorkflowTools newToolsCheckedBy(PermissionService permissionService) {
        return new ProjectWorkflowTools(
            componentDefinitionFacade, projectFacade, projectWorkflowFacade,
            new ScopedProjectGuard(permissionService, projectOwnershipService, projectWorkflowService,
                scopedConnectionGuard),
            mock(ObjectProvider.class), mock(ToolArtifactRecorder.class), mock(ObjectProvider.class),
            mock(ObjectProvider.class),
            workspaceConnectionFacade,
            workspaceFacade);
    }

    private ProjectWorkflowTools newTools(ToolArtifactRecorder toolArtifactRecorder) {
        return newTools(toolArtifactRecorder, null);
    }

    @SuppressWarnings("unchecked")
    private ProjectWorkflowTools newTools(
        ToolArtifactRecorder toolArtifactRecorder, WorkflowValidatorFacade workflowValidatorFacade) {

        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider = mock(ObjectProvider.class);

        if (workflowValidatorFacade != null) {
            lenient().when(workflowValidatorFacadeProvider.getIfAvailable())
                .thenReturn(workflowValidatorFacade);
        }

        return new ProjectWorkflowTools(
            componentDefinitionFacade, projectFacade, projectWorkflowFacade,
            new ScopedProjectGuard(new GrantingPermissionService(), projectOwnershipService, projectWorkflowService,
                scopedConnectionGuard),
            persistedWorkflowCheckerProvider, toolArtifactRecorder, workflowEditFacadeProvider,
            workflowValidatorFacadeProvider,
            workspaceConnectionFacade, workspaceFacade);
    }

    private void stubApply(String workflowId, long projectWorkflowId, int version) {
        when(projectWorkflowFacade.applyWorkflow(
            eq(workflowId), eq(DEFINITION), eq(version), isNull(), anyLong(), isNull()))
                .thenReturn(
                    new WorkflowApplyResultDTO(buildDto(workflowId, projectWorkflowId, version + 1), List.of()));
    }

    private static ProjectWorkflow buildProjectWorkflow(long id, long projectId, String workflowId) {
        ProjectWorkflow projectWorkflow = new ProjectWorkflow(projectId, 1, workflowId);

        ReflectionTestUtils.setField(projectWorkflow, "id", id);

        return projectWorkflow;
    }

    private static ProjectWorkflowDTO buildDto(String workflowUuid, String label, @Nullable String description) {
        Map<String, Object> definition = new HashMap<>();

        definition.put("label", label);
        definition.put("tasks", List.of());

        if (description != null) {
            definition.put("description", description);
        }

        Workflow workflow = new Workflow(workflowUuid, JsonUtils.write(definition), Workflow.Format.JSON);

        return new ProjectWorkflowDTO(workflow, new ProjectWorkflow(1L), false);
    }

    private static ProjectWorkflowDTO buildDtoWithDefinition(String workflowUuid, String definition, int version) {
        ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);

        lenient().when(projectWorkflowDTO.getId())
            .thenReturn(workflowUuid);
        lenient().when(projectWorkflowDTO.getDefinition())
            .thenReturn(definition);
        lenient().when(projectWorkflowDTO.getVersion())
            .thenReturn(version);

        return projectWorkflowDTO;
    }

    private static ProjectWorkflowDTO buildDto(String workflowUuid, long projectWorkflowId, int version) {
        Workflow workflow = new Workflow(workflowUuid, WORKFLOW_DTO_DEFINITION, Workflow.Format.JSON);

        workflow.setVersion(version);

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(projectWorkflowId);

        return new ProjectWorkflowDTO(workflow, projectWorkflow, false);
    }
}
