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

package com.bytechef.platform.workflow.test.facade;

import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.AI_AGENT_RESPONSE;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.COMPONENT_NAME;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.EVALUATION_PROBE_EXPRESSION;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.GATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.repository.WorkflowNodeTestOutputRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationRepository;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.AiAgentCalls;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.AiAgentCalls.AiAgentCall;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.EvaluationProbe;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TaskGate;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TaskGates;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.facade.PausedTestRuns.PausedTestRun;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = TestWorkflowExecutorIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.execution.agent.max-subflow-depth=3", "bytechef.workflow.repository.jdbc.enabled=true"
    })
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
class AiAgentTestFacadeIntTest {

    private static final String AI_AGENT_NODE_NAME = "aiAgent1";
    private static final String CONVERSATION_ID = "conv-123";
    private static final long ENVIRONMENT_ID = Environment.STAGING.ordinal();
    private static final String MESSAGE = "Hello, AI agent!";
    private static final String OTHER_TENANT_ID = "other";
    private static final String PREVIOUS_NODE_NAME = "echo1";
    private static final long TIMEOUT_SECONDS = 10;

    @MockitoBean
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private AiAgentCalls aiAgentCalls;

    @Autowired
    private AiAgentTestFacade aiAgentTestFacade;

    @Autowired
    private EvaluationProbe evaluationProbe;

    @Autowired
    private TaskGates taskGates;

    @Autowired
    private EditorTempFileStorage editorTempFileStorage;

    @Autowired
    private TestWorkflowExecutor testWorkflowExecutor;

    @Autowired
    private TransientTestWorkflows transientTestWorkflows;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowNodeTestOutputRepository workflowNodeTestOutputRepository;

    @Autowired
    private WorkflowNodeTestOutputService workflowNodeTestOutputService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestConfigurationRepository workflowTestConfigurationRepository;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @MockitoBean
    private WorkflowVariablesResolver workflowVariablesResolver;

    @AfterEach
    void afterEach() {
        evictPausedTestRuns();

        Map<?, ?> registrations = getRegistrations();

        registrations.clear();

        aiAgentCalls.reset();
        evaluationProbe.reset();
        taskGates.reset();

        reset(editorTempFileStorage);

        workflowNodeTestOutputRepository.deleteAll();
        workflowTestConfigurationRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(Objects.requireNonNull(workflow.getId()));
        }
    }

    @Test
    void testExecuteAiAgentActionResolvesParametersAndExecutesAction() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "echo1", "type": "testComponent/v1/echo", "parameters": {"greeting": "hi"}},
                        {
                            "name": "aiAgent1",
                            "type": "aiComponent/v1/chat",
                            "parameters": {"model": "${modelName}", "systemPrompt": "=echo1.greeting"}
                        }
                    ]
                }
                """);

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of("modelName", "gpt-4"), workflowId,
                List.of(new WorkflowTestConfigurationConnection(42L, "apiKey", AI_AGENT_NODE_NAME))));

        savePreviousNodeOutput(workflowId, Map.of("greeting", "Good morning"));

        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), isNull(), isNull(), isNull(), isNull(), eq(workflowId), any(),
                any(), any(), eq(ENVIRONMENT_ID), isNull(), eq(true), isNull(), isNull(), isNull()))
                    .thenReturn("AI response");

        Object result = aiAgentTestFacade.executeAiAgentAction(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        assertThat(result).isEqualTo("AI response");

        ExecutePerformArguments executePerformArguments = captureExecutePerform(workflowId);

        assertThat(executePerformArguments.parameters())
            .containsEntry("model", "gpt-4")
            .containsEntry("systemPrompt", "Good morning");
        assertThat(executePerformArguments.connectionIds()).isEqualTo(Map.of("apiKey", 42L));
    }

    @Test
    void testExecuteAiAgentActionResolvesWorkflowVariables() {
        String workflowId = createWorkflow(
            getAiAgentWorkflowDefinition("{\"systemPrompt\": \"${vars.PROMPT}\"}", ""));

        when(workflowVariablesResolver.resolveForWorkflow(workflowId, ENVIRONMENT_ID))
            .thenReturn(Map.of("PROMPT", "Be brief"));
        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(), any())).thenReturn("result");

        aiAgentTestFacade.executeAiAgentAction(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        ExecutePerformArguments executePerformArguments = captureExecutePerform(workflowId);

        assertThat(executePerformArguments.parameters()).containsEntry("systemPrompt", "Be brief");
    }

    @Test
    void testExecuteAiAgentActionSetsConversationIdAndUserPrompt() {
        String workflowId = createWorkflow(getAiAgentWorkflowDefinition("{}", ""));

        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(), any())).thenReturn("result");

        aiAgentTestFacade.executeAiAgentAction(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        ExecutePerformArguments executePerformArguments = captureExecutePerform(workflowId);

        assertThat(executePerformArguments.parameters())
            .containsEntry("conversationId", CONVERSATION_ID)
            .containsEntry("userPrompt", MESSAGE)
            .containsEntry("attachments", List.of());
    }

    @Test
    void testExecuteAiAgentActionThrowsWhenWorkflowTaskNotFound() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "differentNode", "type": "aiComponent/v1/chat", "parameters": {}}
                    ]
                }
                """);

        assertThatThrownBy(
            () -> aiAgentTestFacade.executeAiAgentAction(
                workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(AI_AGENT_NODE_NAME);

        verifyNoInteractions(actionDefinitionFacade);
    }

    @Test
    void testExecuteAiAgentActionEvaluatesExtensions() {
        String workflowId =
            createWorkflow(getAiAgentWorkflowDefinition("{}", ", \"clusterElements\": {\"tools\": \"${toolsList}\"}"));

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of("toolsList", List.of("tool1", "tool2")), workflowId, List.of()));

        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(), any())).thenReturn("result");

        aiAgentTestFacade.executeAiAgentAction(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        ExecutePerformArguments executePerformArguments = captureExecutePerform(workflowId);

        assertThat(executePerformArguments.extensions())
            .containsEntry("clusterElements", Map.of("tools", List.of("tool1", "tool2")));
    }

    @Test
    void testExecuteAiAgentActionResolvesConnectionIds() {
        String workflowId = createWorkflow(getAiAgentWorkflowDefinition("{}", ""));

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of(), workflowId,
                List.of(
                    new WorkflowTestConfigurationConnection(100L, "openaiKey", AI_AGENT_NODE_NAME),
                    new WorkflowTestConfigurationConnection(200L, "anthropicKey", AI_AGENT_NODE_NAME),
                    new WorkflowTestConfigurationConnection(300L, "otherKey", PREVIOUS_NODE_NAME))));

        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(), any())).thenReturn("result");

        aiAgentTestFacade.executeAiAgentAction(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        ExecutePerformArguments executePerformArguments = captureExecutePerform(workflowId);

        assertThat(executePerformArguments.connectionIds())
            .isEqualTo(Map.of("openaiKey", 100L, "anthropicKey", 200L));
    }

    @Test
    void testPlaygroundRunIsAOneTaskPausableJob() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [{"name": "trigger1", "type": "testComponent/v1/start"}],
                    "tasks": [
                        {"name": "echo1", "type": "testComponent/v1/echo", "parameters": {}},
                        {
                            "name": "aiAgent1",
                            "type": "aiAgent/v1/chat",
                            "metadata": {"ui": {"nodePosition": {"x": 1, "y": 2}}},
                            "parameters": {"systemPrompt": "Be brief", "userPrompt": "Saved prompt"},
                            "clusterElements": {
                                "model": {"name": "model1", "type": "testModel/v1/model", "parameters": {"size": 3}}
                            }
                        },
                        {"name": "fail1", "type": "testComponent/v1/fail", "parameters": {}}
                    ]
                }
                """);

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        JobDTO jobDTO = getFinishedJob(playgroundRun);

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(TransientTestWorkflows.isTransientId(jobDTO.workflowId())).isTrue();
        assertThat(jobDTO.metadata()
            .get(MetadataConstants.PAUSABLE_TEST_RUN)).isEqualTo(true);
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> {
                assertThat(taskExecutionDTO.output()).isEqualTo(AI_AGENT_RESPONSE);

                WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

                assertThat(workflowTask.getName()).isEqualTo(AI_AGENT_NODE_NAME);
                assertThat(workflowTask.getMetadata())
                    .containsEntry("ui", Map.of("nodePosition", Map.of("x", 1, "y", 2)));
                assertThat(workflowTask.getExtension("clusterElements", Map.class, Map.of()))
                    .isEqualTo(
                        Map.of(
                            "model",
                            Map.of("name", "model1", "type", "testModel/v1/model", "parameters", Map.of("size", 3))));
            });

        assertThat(getOnlyAiAgentCall().parameters())
            .isEqualTo(
                Map.of(
                    "attachments", List.of(), "conversationId", CONVERSATION_ID, "systemPrompt", "Be brief",
                    "userPrompt", MESSAGE));
        verifyNoInteractions(actionDefinitionFacade);
    }

    @Test
    void testRealWorkflowIdAndEnvironmentReachTheHandler() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of(), workflowId,
                List.of(new WorkflowTestConfigurationConnection(42L, "apiKey", AI_AGENT_NODE_NAME))));

        getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        Map<String, Object> metadata = getOnlyAiAgentCall().metadata();

        assertThat(metadata).containsEntry(MetadataConstants.WORKFLOW_ID, workflowId);
        assertThat(MapUtils.getLong(metadata, MetadataConstants.ENVIRONMENT_ID)).isEqualTo(ENVIRONMENT_ID);
        assertThat(MapUtils.getMap(metadata, MetadataConstants.CONNECTION_IDS, Long.class, Map.of()))
            .isEqualTo(Map.of("apiKey", 42L));
    }

    @Test
    void testPreviousSampleOutputsResolveInTheTask() throws Exception {
        String workflowId = createWorkflow(
            getPlaygroundWorkflowDefinition("{\"model\": \"${modelName}\", \"systemPrompt\": \"=echo1.greeting\"}"));

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(ENVIRONMENT_ID, Map.of("modelName", "gpt-4"), workflowId, List.of()));

        savePreviousNodeOutput(workflowId, Map.of("greeting", "Good morning"));

        getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        assertThat(getOnlyAiAgentCall().parameters())
            .containsEntry("model", "gpt-4")
            .containsEntry("systemPrompt", "Good morning");
    }

    @Test
    void testPlaygroundRunResolvesTheVariablesOfTheSavedWorkflow() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{\"systemPrompt\": \"${vars.PROMPT}\"}"));

        when(workflowVariablesResolver.resolveForWorkflow(workflowId, ENVIRONMENT_ID))
            .thenReturn(Map.of("PROMPT", "Be brief"));

        getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        assertThat(getOnlyAiAgentCall().parameters()).containsEntry("systemPrompt", "Be brief");

        verify(workflowVariablesResolver, never()).resolveForWorkflow(
            argThat(TransientTestWorkflows::isTransientId), anyLong());
    }

    @Test
    void testParametersAreEvaluatedOnceBeforeTheAgentRuns() throws Exception {
        String workflowId = createWorkflow(
            getPlaygroundWorkflowDefinition("{\"systemPrompt\": \"%s\"}".formatted(EVALUATION_PROBE_EXPRESSION)));

        aiAgentCalls.blockNextCall();

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        TaskGate taskGate = taskGates.get(GATE);

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(evaluationProbe.getCalls()).isEqualTo(1);

        taskGate.release();

        getFinishedJob(playgroundRun);

        assertThat(getOnlyAiAgentCall().parameters()).containsEntry("systemPrompt", EVALUATION_PROBE_EXPRESSION);
    }

    @Test
    void testPreviousSampleOutputWinsOverAnEquallyNamedTestInput() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{\"systemPrompt\": \"=echo1.greeting\"}"));

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of(PREVIOUS_NODE_NAME, Map.of("greeting", "From the test input")), workflowId,
                List.of()));

        savePreviousNodeOutput(workflowId, Map.of("greeting", "From the sample output"));

        getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        assertThat(getOnlyAiAgentCall().parameters()).containsEntry("systemPrompt", "From the sample output");
    }

    @Test
    void testDataPillInTheMessageResolvesFromSampleOutputs() throws Exception {
        String workflowId = createWorkflow(
            getPlaygroundWorkflowDefinition("{}").replace(PREVIOUS_NODE_NAME, "previous"));

        savePreviousNodeOutput(workflowId, "previous", Map.of("name", "Ada"));

        getFinishedJob(startPlaygroundRun(workflowId, "Hi ${previous.name}"));

        assertThat(getOnlyAiAgentCall().parameters()).containsEntry("userPrompt", "Hi Ada");
    }

    @Test
    void testAttachmentsReachTheHandlerAsFileEntries() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        when(editorTempFileStorage.storeFileContent("note.txt", "Hello from a file"))
            .thenReturn(new FileEntry("note.txt", "base64://note"));

        PlaygroundRun playgroundRun = startPlaygroundRun(
            workflowId, MESSAGE,
            List.of(
                Map.of(
                    "contentType", "text/plain", "name", "note.txt", "content",
                    List.of(Map.of("text", "<attachment name=note.txt>Hello from a file</attachment>")))));

        getFinishedJob(playgroundRun);

        AiAgentCall aiAgentCall = getOnlyAiAgentCall();

        assertThat(MapUtils.getList(aiAgentCall.parameters(), "attachments", FileEntry.class, List.of()))
            .containsExactly(new FileEntry("note.txt", "base64://note"));
    }

    @Test
    void testNestedAgentRuns() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "echo1", "type": "testComponent/v1/echo", "parameters": {}},
                        {
                            "name": "condition1",
                            "type": "condition/v1",
                            "parameters": {
                                "rawExpression": true,
                                "expression": "=false",
                                "caseTrue": [
                                    {
                                        "name": "aiAgent1",
                                        "type": "aiAgent/v1/chat",
                                        "parameters": {"systemPrompt": "=echo1.greeting"}
                                    }
                                ]
                            }
                        }
                    ]
                }
                """);

        savePreviousNodeOutput(workflowId, Map.of("greeting", "Good morning"));

        JobDTO jobDTO = getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.taskExecutions()).hasSize(1);
        assertThat(getOnlyAiAgentCall().parameters())
            .containsEntry("systemPrompt", "Good morning")
            .containsEntry("userPrompt", MESSAGE);
    }

    @Test
    void testDisabledAgentRuns() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "aiAgent1", "type": "aiAgent/v1/chat", "disabled": true, "parameters": {}}
                    ]
                }
                """);

        getFinishedJob(startPlaygroundRun(workflowId, MESSAGE));

        assertThat(getOnlyAiAgentCall().parameters()).containsEntry("userPrompt", MESSAGE);
    }

    @Test
    void testPlaygroundRunShowsWhichElementAnAdministratorDisabled() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "aiAgent1",
                            "type": "testComponent/v1/disabledModel",
                            "parameters": {},
                            "clusterElements": {
                                "model": {"name": "model_1", "type": "disabledComponent/v1/model", "parameters": {}}
                            }
                        }
                    ]
                }
                """);

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        assertThat(getFinishedJob(playgroundRun).status()).isEqualTo(Job.Status.FAILED);
        assertThat(playgroundRun.events)
            .filteredOn(event -> "task_failed".equals(event.get("event")))
            .singleElement()
            .asString()
            .contains("'model_1'", "which is disabled by an administrator");
    }

    @Test
    void testStartAiAgentTestThrowsWhenWorkflowTaskNotFound() {
        String workflowId = createWorkflow("{\"tasks\": []}");

        assertThatThrownBy(() -> startPlaygroundRun(workflowId, MESSAGE))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(AI_AGENT_NODE_NAME);

        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationSurvivesAPause() throws Exception {
        TenantContext.callWithTenantId(OTHER_TENANT_ID, () -> {
            String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

            PlaygroundRun playgroundRun = startPausedPlaygroundRun(workflowId);

            assertThat(playgroundRun.getEventNames())
                .contains("approval_request")
                .endsWith("suspended");
            assertThat(transientTestWorkflows.fetch(getPausedWorkflowId(playgroundRun))).isPresent();

            PlaygroundRun resumedPlaygroundRun = new PlaygroundRun();

            TestRunResumeOutcome testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
                playgroundRun.getJobId(), Map.of("approved", true), key -> resumedPlaygroundRun,
                (key, future) -> resumedPlaygroundRun.setFuture(future), key -> resumedPlaygroundRun.complete());

            assertThat(testRunResumeOutcome).isEqualTo(TestRunResumeOutcome.RESUMED);

            JobDTO jobDTO = getFinishedJob(resumedPlaygroundRun);

            assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
            assertThat(jobDTO.id()).isEqualTo(playgroundRun.getJobId());
            assertThat(aiAgentCalls.get()).hasSize(2);
            assertThat(getRegistrations()).isEmpty();

            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "chat", "streamChat"
    })
    void testApprovalInAWorkflowCalledByTheAgentPausesAndResumesTheRun(String actionName) throws Exception {
        String calledWorkflowId = createWorkflow(getApprovalWorkflowDefinition());
        String workflowId = createWorkflow(
            getPlaygroundWorkflowDefinition("{}").replace("aiAgent/v1/chat", "aiAgent/v1/" + actionName));

        aiAgentCalls.callWorkflowNextCall(calledWorkflowId);

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        assertThat(playgroundRun.awaitResult()).isNull();
        assertThat(playgroundRun.getEventNames())
            .contains("approval_request")
            .endsWith("suspended");

        PlaygroundRun resumedPlaygroundRun = new PlaygroundRun();

        TestRunResumeOutcome testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
            playgroundRun.getJobId(), Map.of("approved", true), key -> resumedPlaygroundRun,
            (key, future) -> resumedPlaygroundRun.setFuture(future), key -> resumedPlaygroundRun.complete());

        assertThat(testRunResumeOutcome).isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getFinishedJob(resumedPlaygroundRun);

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.taskExecutions()).hasSize(1);

        List<AiAgentCall> calls = aiAgentCalls.get();

        assertThat(calls).hasSize(2);

        AiAgentCall resumedCall = calls.getLast();

        assertThat(String.valueOf(resumedCall.metadata()
            .get(MetadataConstants.RESUME_DATA))).contains("status=completed", "approved=true");
        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testStopWhileTheAgentWaitsForAWorkflowItCalledStopsTheRun() throws Exception {
        String calledWorkflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "block", "type": "testComponent/v1/block", "parameters": {"gate": "called"}}
                    ]
                }
                """);
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        aiAgentCalls.callWorkflowNextCall(calledWorkflowId);

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        TaskGate taskGate = taskGates.get("called");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        testWorkflowExecutor.stop(playgroundRun.getJobId());

        assertThat(getFinishedJob(playgroundRun).status()).isEqualTo(Job.Status.STOPPED);
        assertThat(aiAgentCalls.get()).hasSize(1);
        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedAfterTheRun() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        aiAgentCalls.blockNextCall();

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        TaskGate taskGate = taskGates.get(GATE);

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(getRegistrations()).hasSize(1);

        taskGate.release();

        assertThat(getFinishedJob(playgroundRun).status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedAfterAFailedRun() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        aiAgentCalls.failNextCall();

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        assertThat(getFinishedJob(playgroundRun).status()).isEqualTo(Job.Status.FAILED);
        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedWhenARunningRunIsStopped() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        aiAgentCalls.blockNextCall();

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        TaskGate taskGate = taskGates.get(GATE);

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        testWorkflowExecutor.stop(playgroundRun.getJobId());

        assertThat(getFinishedJob(playgroundRun).status()).isEqualTo(Job.Status.STOPPED);
        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedWhenAPausedRunIsStopped() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        PlaygroundRun playgroundRun = startPausedPlaygroundRun(workflowId);

        testWorkflowExecutor.stop(playgroundRun.getJobId());

        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedOnEviction() throws Exception {
        TenantContext.callWithTenantId(OTHER_TENANT_ID, () -> {
            String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

            startPausedPlaygroundRun(workflowId);

            return null;
        });

        assertThat(getRegistrations()).hasSize(1);

        CompletableFuture<Void> evictionFuture = CompletableFuture.runAsync(this::evictPausedTestRuns);

        evictionFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(getRegistrations()).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedWhenTheStartFails() {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        assertThatThrownBy(
            () -> aiAgentTestFacade.startAiAgentTest(
                workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), key -> {
                    throw new IllegalStateException("No stream");
                }, (key, future) -> {}, key -> {}))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No stream")
                    .hasNoSuppressedExceptions();

        assertThat(getRegistrations()).isEmpty();
        assertThat(aiAgentCalls.get()).isEmpty();
    }

    @Test
    void testSameConversationAndEnvironmentAcrossTwoRuns() throws Exception {
        String workflowId = createWorkflow(getPlaygroundWorkflowDefinition("{}"));

        getFinishedJob(startPlaygroundRun(workflowId, "First message"));
        getFinishedJob(startPlaygroundRun(workflowId, "Second message"));

        List<AiAgentCall> calls = aiAgentCalls.get();

        assertThat(calls)
            .extracting(aiAgentCall -> aiAgentCall.parameters()
                .get("userPrompt"))
            .containsExactly("First message", "Second message");
        assertThat(calls).allSatisfy(aiAgentCall -> {
            assertThat(aiAgentCall.parameters()).containsEntry("conversationId", CONVERSATION_ID);
            assertThat(MapUtils.getLong(aiAgentCall.metadata(), MetadataConstants.ENVIRONMENT_ID))
                .isEqualTo(ENVIRONMENT_ID);
        });
    }

    @Test
    void testEvalPathStillRunsWithoutAJob() {
        String workflowId = createWorkflow(getAiAgentWorkflowDefinition("{}", ""));

        when(
            actionDefinitionFacade.executePerform(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(), any())).thenReturn("result");

        AiAgentTestResult aiAgentTestResult = aiAgentTestFacade.executeAiAgentActionWithUsage(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, MESSAGE, List.of(), Map.of());

        assertThat(aiAgentTestResult.output()).isEqualTo("result");
        assertThat(captureExecutePerform(workflowId).parameters()).containsEntry("userPrompt", MESSAGE);
        assertThat(aiAgentCalls.get()).isEmpty();
        assertThat(getRegistrations()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private ExecutePerformArguments captureExecutePerform(String workflowId) {
        ArgumentCaptor<Map<String, ?>> parametersCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, Long>> connectionIdsCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, ?>> extensionsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(actionDefinitionFacade).executePerform(
            eq("aiComponent"), eq(1), eq("chat"), isNull(), isNull(), isNull(), isNull(), eq(workflowId),
            parametersCaptor.capture(), connectionIdsCaptor.capture(), extensionsCaptor.capture(), eq(ENVIRONMENT_ID),
            isNull(), eq(true), isNull(), isNull(), isNull());

        return new ExecutePerformArguments(
            (Map<String, Object>) parametersCaptor.getValue(), connectionIdsCaptor.getValue(),
            (Map<String, Object>) extensionsCaptor.getValue());
    }

    private String createWorkflow(String definition) {
        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return Objects.requireNonNull(workflow.getId());
    }

    private static String getAiAgentWorkflowDefinition(String parameters, String extensions) {
        return """
            {
                "tasks": [
                    {"name": "aiAgent1", "type": "aiComponent/v1/chat", "parameters": %s%s}
                ]
            }
            """.formatted(parameters, extensions);
    }

    private void evictPausedTestRuns() {
        PausedTestRuns pausedTestRuns = getPausedTestRuns();

        Cache<?, ?> cache = (Cache<?, ?>) Objects.requireNonNull(
            ReflectionTestUtils.getField(pausedTestRuns, "cache"));

        Policy.FixedExpiration<?, ?> fixedExpiration = cache.policy()
            .expireAfterAccess()
            .orElseThrow();

        Duration expiresAfter = fixedExpiration.getExpiresAfter();

        fixedExpiration.setExpiresAfter(Duration.ZERO);

        try {
            pausedTestRuns.cleanUp();
        } finally {
            fixedExpiration.setExpiresAfter(expiresAfter);
        }
    }

    private static JobDTO getFinishedJob(PlaygroundRun playgroundRun) throws Exception {
        WorkflowTestExecutionDTO workflowTestExecutionDTO = playgroundRun.awaitResult();

        return workflowTestExecutionDTO.job();
    }

    private AiAgentCall getOnlyAiAgentCall() {
        List<AiAgentCall> calls = aiAgentCalls.get();

        assertThat(calls).hasSize(1);

        return calls.getFirst();
    }

    private PausedTestRuns getPausedTestRuns() {
        return (PausedTestRuns) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "pausedTestRuns"));
    }

    private String getPausedWorkflowId(PlaygroundRun playgroundRun) throws InterruptedException {
        PausedTestRun pausedTestRun = getPausedTestRuns().peek(playgroundRun.getJobId())
            .orElseThrow();

        return pausedTestRun.workflowId();
    }

    private static String getApprovalWorkflowDefinition() {
        return """
            {
                "outputs": [{"name": "decision", "value": "${approve}"}],
                "tasks": [
                    {
                        "name": "approve",
                        "type": "suspendTest/v1/suspend",
                        "parameters": {"testRunInteraction": {"type": "approval_request"}}
                    }
                ]
            }
            """;
    }

    private static String getPlaygroundWorkflowDefinition(String parameters) {
        return """
            {
                "tasks": [
                    {"name": "echo1", "type": "testComponent/v1/echo", "parameters": {}},
                    {"name": "aiAgent1", "type": "aiAgent/v1/chat", "parameters": %s}
                ]
            }
            """.formatted(parameters);
    }

    private Map<?, ?> getRegistrations() {
        return (Map<?, ?>) Objects.requireNonNull(
            ReflectionTestUtils.getField(transientTestWorkflows, "workflows"));
    }

    private PlaygroundRun startPausedPlaygroundRun(String workflowId) throws Exception {
        aiAgentCalls.suspendNextCall();

        PlaygroundRun playgroundRun = startPlaygroundRun(workflowId, MESSAGE);

        assertThat(playgroundRun.awaitResult()).isNull();

        return playgroundRun;
    }

    private PlaygroundRun startPlaygroundRun(String workflowId, String message) {
        return startPlaygroundRun(workflowId, message, List.of());
    }

    private PlaygroundRun startPlaygroundRun(String workflowId, String message, List<Object> attachments) {
        PlaygroundRun playgroundRun = new PlaygroundRun();

        aiAgentTestFacade.startAiAgentTest(
            workflowId, AI_AGENT_NODE_NAME, ENVIRONMENT_ID, CONVERSATION_ID, message, attachments,
            key -> playgroundRun, (key, future) -> playgroundRun.setFuture(future), key -> playgroundRun.complete());

        return playgroundRun;
    }

    private void savePreviousNodeOutput(String workflowId, Map<String, ?> sampleOutput) {
        savePreviousNodeOutput(workflowId, PREVIOUS_NODE_NAME, sampleOutput);
    }

    private void savePreviousNodeOutput(String workflowId, String workflowNodeName, Map<String, ?> sampleOutput) {
        workflowNodeTestOutputService.save(
            workflowId, workflowNodeName, WorkflowNodeType.ofType(COMPONENT_NAME + "/v1/echo"),
            new OutputResponse(new StringProperty(ComponentDsl.string("sample")), sampleOutput), false,
            ENVIRONMENT_ID);
    }

    private record ExecutePerformArguments(
        Map<String, Object> parameters, Map<String, Long> connectionIds, Map<String, Object> extensions) {
    }

    private static final class PlaygroundRun implements SseStreamBridge {

        private final CountDownLatch completeLatch = new CountDownLatch(1);
        private final List<Map<?, ?>> events = new CopyOnWriteArrayList<>();
        private final AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference =
            new AtomicReference<>();
        private final CountDownLatch startLatch = new CountDownLatch(1);

        @Override
        public void onEvent(Object payload) {
            if (payload instanceof Map<?, ?> event) {
                events.add(event);

                if ("start".equals(event.get("event"))) {
                    startLatch.countDown();
                }
            }
        }

        private WorkflowTestExecutionDTO awaitResult() throws Exception {
            CompletableFuture<WorkflowTestExecutionDTO> future = futureReference.get();

            WorkflowTestExecutionDTO workflowTestExecutionDTO = future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            assertThat(completeLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            return workflowTestExecutionDTO;
        }

        private void complete() {
            completeLatch.countDown();
        }

        private List<String> getEventNames() {
            return events.stream()
                .map(event -> String.valueOf(event.get("event")))
                .toList();
        }

        private long getJobId() throws InterruptedException {
            assertThat(startLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            return events.stream()
                .filter(event -> "start".equals(event.get("event")))
                .map(event -> (Map<?, ?>) event.get("payload"))
                .map(payload -> Long.parseLong((String) payload.get("jobId")))
                .findFirst()
                .orElseThrow();
        }

        private void setFuture(CompletableFuture<WorkflowTestExecutionDTO> future) {
            futureReference.set(future);
        }
    }
}
