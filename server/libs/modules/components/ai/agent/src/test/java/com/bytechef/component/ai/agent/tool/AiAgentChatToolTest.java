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

package com.bytechef.component.ai.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.action.AbstractAiAgentChatAction;
import com.bytechef.component.ai.agent.action.AiAgentChatAction;
import com.bytechef.component.ai.agent.action.AiAgentStreamChatAction;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsApprovalToolGate;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsAskUserQuestionTool;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsAutoMemoryTool;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsListDirectoryTool;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsSkillsTool;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsTaskTool;
import com.bytechef.component.ai.agent.utils.cluster.workspace.AgentWorkspaceResolver;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.approval.cluster.tool.RequestApprovalApprovalTool;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableComponentDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.script.cluster.tool.ScriptJavaScriptTool;
import com.bytechef.component.workflow.cluster.WorkflowCallAiAgentTool;
import com.bytechef.component.workflow.cluster.WorkflowCallWorkflowTool;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalType;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.ai.tool.util.ToolNameUtils;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.context.ContextFactoryImpl;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ActionDefinitionServiceImpl;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionServiceImpl;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockingDetails;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentChatToolTest {

    private static final Map<String, Object> AGENT_PARAMETERS = Map.of("format", "SIMPLE", "userPrompt", "Send it");
    private static final String APPROVAL_DENIAL =
        "an agent that another agent calls cannot pause for an approval";
    private static final long CONNECTION_ID = 42L;
    private static final long JOB_ID = 200L;
    private static final long JOB_PRINCIPAL_ID = 5L;
    private static final String MADE_UP_API_KEY = "made-up-api-key-for-this-test";
    private static final long PROJECT_ID = 8L;
    private static final long SKILL_ID = 3L;
    private static final long TASK_EXECUTION_ID = 10L;
    private static final String TOOL_INPUT = """
        {
          "questions": [
            {
              "question": "Which library should be used?",
              "header": "Library",
              "options": [
                {"label": "A", "description": "The first"},
                {"label": "B", "description": "The second"}
              ],
              "multiSelect": false
            }
          ]
        }
        """;
    private static final String WORKFLOW_ID = "workflow1";
    private static final long WORKSPACE_ID = 9L;

    private final AiAutoMemoryService aiAutoMemoryService = mock(AiAutoMemoryService.class);
    private final AiSkillFacade aiSkillFacade = mock(AiSkillFacade.class);
    private final ApplicationEventPublisher applicationEventPublisher = mock(ApplicationEventPublisher.class);
    private final List<ToolCall> checkedToolCalls = new ArrayList<>();
    private final List<ToolCall> recordedToolCalls = new ArrayList<>();
    private final List<ClusterElementContext> sendMessageContexts = new ArrayList<>();
    private final Set<String> disabledActions = new HashSet<>();
    private final EditorLogFileStorage editorLogFileStorage = mock(EditorLogFileStorage.class);
    private final LogFileStorage logFileStorage = mock(LogFileStorage.class);
    private final ContextFactory contextFactory = createContextFactory();
    private final List<ActionContext> nestedAgentContexts = new ArrayList<>();
    private final List<ActionContextAware> pauseContexts = new ArrayList<>();
    private final AtomicReference<ActionContext> performedContext = new AtomicReference<>();
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final AtomicInteger remoteToolCalls = new AtomicInteger();
    private final SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
    private final SubflowResolver subflowResolver = mock(SubflowResolver.class);
    private final SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);
    private final Map<String, String> toolInputs = new HashMap<>();

    @TempDir
    private Path workspaceBaseDirectory;

    @Test
    void testNestedAgentContextLeadsToTheRunWithoutControlOverIt() throws Exception {
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);
        ActionContextAware contextWithoutRunControl = mock(ActionContextAware.class);
        ActionContextAware parentJobActionContext = mock(ActionContextAware.class);

        when(clusterElementContext.getEnvironmentId()).thenReturn(2L);
        when(clusterElementContext.toActionContext("component", 1, "action", null))
            .thenReturn(parentJobActionContext);
        when(parentJobActionContext.withoutRunControl()).thenReturn(contextWithoutRunControl);

        performWith(clusterElementContext);

        assertThat(performedContext.get()).isInstanceOf(JobContextAware.class);

        JobContextAware jobContextAware = (JobContextAware) performedContext.get();

        assertThat(jobContextAware.getEnvironmentId()).isEqualTo(2L);
        assertThat(jobContextAware.toActionContext("component", 1, "action", null)).isSameAs(contextWithoutRunControl);
    }

    @Test
    void testContextWithoutAJobIsNotJobAware() throws Exception {
        performWith(mock(ClusterElementContext.class));

        assertThat(performedContext.get()).isNotNull()
            .isNotInstanceOf(JobContextAware.class);
    }

    @Test
    void testTheToolNamesTheActionItRuns() {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> null;

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();
        when(actionDefinition.getName()).thenReturn("chat");

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        assertThat(toolFunction.actionName()).isEqualTo("chat");
    }

    @Test
    void testAToolOfANestedAgentRunsWhenNoRuleApplies() throws Exception {
        ActionContextAware actionContext = createRunContext(false);

        Object result = runAgent(actionContext, 1, toolCall -> new Decision.Allow());

        assertThat(result).isEqualTo("sent");
        assertThat(sendMessageContexts).hasSize(1);
        assertThat(actionContext.getSuspend()).isNull();
    }

    @Test
    void testAToolOfANestedAgentIsCheckedWithTheFactsOfTheRun() throws Exception {
        runAgent(createRunContext(false), 1, toolCall -> new Decision.Allow());

        assertSendMessageFacts(checkedToolCalls);
        assertSendMessageFacts(recordedToolCalls);
    }

    @Test
    void testAToolOfADeeperNestedAgentIsCheckedWithTheFactsOfTheRun() throws Exception {
        for (int depth = 2; depth <= 3; depth++) {
            checkedToolCalls.clear();

            assertThat(runAgent(createRunContext(false), depth, toolCall -> new Decision.Allow())).isEqualTo("sent");

            assertThat(checkedToolCalls).hasSize(depth + 1);
            assertThat(checkedToolCalls).allSatisfy(AiAgentChatToolTest::assertRunFacts);

            assertSendMessageFacts(checkedToolCalls);
        }
    }

    @Test
    void testABlockedToolOfANestedAgentDoesNotRun() throws Exception {
        for (int depth = 1; depth <= 3; depth++) {
            Object result = runAgent(
                createRunContext(false), depth,
                toolCall -> isSendMessage(toolCall) ? new Decision.Block("Not in this workspace.")
                    : new Decision.Allow());

            assertThat(String.valueOf(result)).contains("Not in this workspace.");
        }

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testARuleThatRequiresApprovalDeniesTheToolOfANestedAgent() throws Exception {
        for (int depth = 1; depth <= 3; depth++) {
            ActionContextAware actionContext = createRunContext(false);

            Object result = runAgent(actionContext, depth, AiAgentChatToolTest::requireApprovalOfSendMessage);

            assertThat(String.valueOf(result)).contains(APPROVAL_DENIAL);
            assertThat(actionContext.getSuspend()).isNull();
        }

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testAFailedRuleCheckDeniesTheToolOfANestedAgent() throws Exception {
        Object result = runAgent(createRunContext(false), 1, toolCall -> {
            if (isSendMessage(toolCall)) {
                throw new IllegalStateException("The workspace could not be read");
            }

            return new Decision.Allow();
        });

        assertThat(String.valueOf(result)).contains("could not be checked");
        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testAnEditorRunOfANestedAgentIsCheckedByWorkflowAndNeverPauses() throws Exception {
        for (int depth = 1; depth <= 2; depth++) {
            checkedToolCalls.clear();

            ActionContextAware actionContext = createRunContext(true);

            Object result = runAgent(actionContext, depth, AiAgentChatToolTest::requireApprovalOfSendMessage);

            assertThat(String.valueOf(result)).contains(APPROVAL_DENIAL);
            assertThat(actionContext.getSuspend()).isNull();

            ToolCall toolCall = checkedToolCalls.getLast();

            assertThat(toolCall.toolName()).isEqualTo("sendMessage");
            assertThat(toolCall.jobId()).isNull();
            assertThat(toolCall.taskExecutionId()).isNull();
            assertThat(toolCall.jobPrincipalId()).isNull();
            assertThat(toolCall.workflowId()).isEqualTo(WORKFLOW_ID);
        }

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testRulesDoNotGiveTheToolsOfANestedAgentAccessToTheRun() throws Exception {
        runAgent(createRunContext(false), 1, toolCall -> new Decision.Allow());

        ClusterElementContextAware sendMessageContext = (ClusterElementContextAware) sendMessageContexts.getFirst();

        assertThat(sendMessageContext.getJobId()).isNull();
        assertThat(sendMessageContext.getWorkflowId()).isNull();
    }

    @Test
    void testAScriptOfASkillOfANestedAgentCannotPauseTheRun() throws Exception {
        Map<String, Object> skillsTool = createSkillsTool();

        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            for (boolean editorEnvironment : List.of(false, true)) {
                for (int depth = 1; depth <= 3; depth++) {
                    pauseContexts.clear();

                    ActionContextAware actionContext = createRunContext(editorEnvironment);

                    Object result = runAgent(actionContext, depth, decisionFunction, skillsTool);

                    assertThat(String.valueOf(result)).contains("cannot pause the run");
                    assertThat(actionContext.getSuspend()).isNull();
                    assertThat(pauseContexts).hasSize(1);

                    ActionContextAware pauseContext = pauseContexts.getFirst();

                    assertThat(pauseContext.getJobId()).isEqualTo(JOB_ID);
                    assertThat(pauseContext.getWorkflowId()).isEqualTo(WORKFLOW_ID);
                    assertThat(pauseContext.getResumeUrl()).isNull();
                    assertThat(pauseContext.getApprovalLinks(Instant.now())).isNull();
                    assertThat(pauseContext.isPausableTestRun()).isFalse();
                }
            }
        }

        verifyNoInteractions(applicationEventPublisher);
    }

    @Test
    void testAScriptToolOfANestedAgentReturnsItsResult() throws Exception {
        Map<String, Object> scriptTool = createScriptTool(
            "function perform(input, context) { return 'Hello ' + input.name; }");

        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            for (boolean editorEnvironment : List.of(false, true)) {
                for (int depth = 1; depth <= 3; depth++) {
                    Object result = runAgent(createRunContext(editorEnvironment), depth, decisionFunction, scriptTool);

                    assertThat(String.valueOf(result)).contains("Hello John");
                }
            }
        }
    }

    @Test
    void testAScriptToolOfANestedAgentCannotPauseTheRun() throws Exception {
        Map<String, Object> scriptTool = createScriptTool(
            "function perform(input, context) { return context.component.wait.pause({}, 'wait_connection'); }");

        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            for (boolean editorEnvironment : List.of(false, true)) {
                for (int depth = 1; depth <= 3; depth++) {
                    pauseContexts.clear();

                    ActionContextAware actionContext = createRunContext(editorEnvironment);

                    Object result = runAgent(actionContext, depth, decisionFunction, scriptTool);

                    assertThat(String.valueOf(result))
                        .contains("An action that a script or a nested agent calls cannot pause the run");
                    assertThat(actionContext.getSuspend()).isNull();
                    assertThat(pauseContexts).hasSize(1);

                    ActionContextAware pauseContext = pauseContexts.getFirst();

                    assertThat(pauseContext.getJobId()).isNull();
                    assertThat(pauseContext.getResumeUrl()).isNull();
                }
            }
        }

        verifyNoInteractions(applicationEventPublisher);
    }

    @Test
    void testAScriptToolOfANestedAgentCannotUseTheConnectionOfTheModel() throws Exception {
        Map<String, Object> scriptTool = createScriptTool(
            "function perform(input, context) { return context.component.wait.pause({}, 'model_1'); }");

        for (int depth = 1; depth <= 3; depth++) {
            Object result = runAgent(createRunContext(false), depth, null, scriptTool);

            assertThat(String.valueOf(result)).contains("Connection with name model_1 does not exist");
        }

        assertThat(pauseContexts).isEmpty();
    }

    @Test
    void testAutoMemoryOfANestedAgentBelongsToTheDeployment() throws Exception {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);
        Project project = mock(Project.class);

        when(project.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(projectDeployment.getProjectId()).thenReturn(PROJECT_ID);
        when(projectDeploymentService.getProjectDeployment(JOB_PRINCIPAL_ID)).thenReturn(projectDeployment);
        when(projectService.getProject(PROJECT_ID)).thenReturn(project);
        when(aiAutoMemoryService.isAvailable()).thenReturn(true);

        toolInputs.put("MemoryView", "{\"path\": \"MEMORY.md\"}");

        AiAutoMemoryOwner aiAutoMemoryOwner = new AiAutoMemoryOwner(
            WORKSPACE_ID, AiAutoMemoryPrincipalType.PROJECT_DEPLOYMENT, JOB_PRINCIPAL_ID, Environment.PRODUCTION);

        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            for (int depth = 1; depth <= 3; depth++) {
                clearInvocations(aiAutoMemoryService);

                ActionContextAware actionContext = createRunContext(false);

                runAgent(
                    actionContext, depth, decisionFunction,
                    createTool("autoMemoryTool_1", "aiAgentUtils/v1/autoMemoryTool", Map.of()));

                verify(aiAutoMemoryService).list(aiAutoMemoryOwner);

                assertThat(actionContext.getSuspend()).isNull();
            }
        }
    }

    @Test
    void testTheWorkspaceOfANestedAgentBelongsToTheRun() throws Exception {
        toolInputs.put("ListDirectory", "{\"path\": \".\"}");

        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            for (int depth = 1; depth <= 3; depth++) {
                ActionContextAware actionContext = createRunContext(false);

                runAgent(
                    actionContext, depth, decisionFunction,
                    createTool("listDirectoryTool_1", "aiAgentUtils/v1/listDirectoryTool", Map.of()));

                assertThat(actionContext.getSuspend()).isNull();
                assertThat(getWorkspaceDirectories()).containsExactly(
                    "public/automation/5/production/workflow-workflow1/default");
            }
        }
    }

    @Test
    void testAToolOfASubagentOfANestedAgentIsCheckedWithTheFactsOfTheRun() throws Exception {
        Map<String, Object> taskTool = createTaskTool(createSendMessageElement());

        for (int depth = 1; depth <= 2; depth++) {
            checkedToolCalls.clear();
            recordedToolCalls.clear();

            Object result = runAgent(createRunContext(false), depth, toolCall -> new Decision.Allow(), taskTool);

            assertThat(String.valueOf(result)).contains("sent");

            assertSendMessageFacts(checkedToolCalls);
            assertSendMessageFacts(recordedToolCalls);
        }

        assertThat(sendMessageContexts).hasSize(2);
    }

    @Test
    void testAToolOfANestedAgentOfASubagentIsCheckedWithTheFactsOfTheRun() throws Exception {
        for (int depth = 1; depth <= 2; depth++) {
            checkedToolCalls.clear();
            recordedToolCalls.clear();

            Map<String, Object> taskTool = createTaskTool(createAgentTool(depth, createSendMessageElement()));

            Object result = runAgent(createRunContext(false), 0, toolCall -> new Decision.Allow(), taskTool);

            assertThat(String.valueOf(result)).contains("sent");

            assertSendMessageFacts(checkedToolCalls);
            assertSendMessageFacts(recordedToolCalls);
        }

        assertThat(sendMessageContexts).hasSize(2);
    }

    @Test
    void testARuleThatRequiresApprovalDeniesTheToolWhenSubagentsAndNestedAgentsAreMixed() throws Exception {
        Map<String, Object> subagentOfNestedAgent = createAgentTool(1, createTaskTool(createSendMessageElement()));
        Map<String, Object> nestedAgentOfSubagent = createTaskTool(createAgentTool(1, createSendMessageElement()));

        for (Map<String, Object> tool : List.of(subagentOfNestedAgent, nestedAgentOfSubagent)) {
            ActionContextAware actionContext = createRunContext(false);

            Object result = runAgent(actionContext, 0, AiAgentChatToolTest::requireApprovalOfSendMessage, tool);

            assertThat(String.valueOf(result)).contains(APPROVAL_DENIAL);
            assertThat(actionContext.getSuspend()).isNull();
        }

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testAnMcpToolOfANestedAgentIsCheckedByTheRules() throws Exception {
        Map<String, Object> mcpTools = createTool("mcpTools_1", "mcpClient/v1/mcpTools", Map.of());

        for (int depth = 1; depth <= 3; depth++) {
            checkedToolCalls.clear();

            Object result = runAgent(
                createRunContext(false), depth,
                toolCall -> "mcpTools".equals(toolCall.toolName()) ? new Decision.Block("Not in this workspace.")
                    : new Decision.Allow(),
                mcpTools);

            assertThat(String.valueOf(result)).contains("Not in this workspace.");

            ToolCall toolCall = checkedToolCalls.getLast();

            assertThat(toolCall.componentName()).isEqualTo("mcpClient");
            assertThat(toolCall.toolCallName()).isEqualTo("remoteSearch");
            assertThat(toolCall.jobId()).isEqualTo(JOB_ID);
            assertThat(toolCall.jobPrincipalId()).isEqualTo(JOB_PRINCIPAL_ID);
        }

        assertThat(remoteToolCalls).hasValue(0);

        assertThat(String.valueOf(
            runAgent(createRunContext(false), 2, toolCall -> new Decision.Allow(), mcpTools))).contains("found");
        assertThat(remoteToolCalls).hasValue(1);
    }

    @Test
    void testAToolOfANestedAgentIsCheckedWhenTheAnswerIsStreamed() throws Exception {
        for (int depth = 1; depth <= 3; depth++) {
            checkedToolCalls.clear();
            recordedToolCalls.clear();

            List<Object> events = streamAgent(createRunContext(false), depth, toolCall -> new Decision.Allow());

            assertThat(String.valueOf(events)).contains("sent");

            assertSendMessageFacts(checkedToolCalls);
            assertSendMessageFacts(recordedToolCalls);
        }

        sendMessageContexts.clear();

        ActionContextAware actionContext = createRunContext(false);

        List<Object> events = streamAgent(actionContext, 2, AiAgentChatToolTest::requireApprovalOfSendMessage);

        assertThat(String.valueOf(events)).contains(APPROVAL_DENIAL);
        assertThat(actionContext.getSuspend()).isNull();
        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testADisabledToolOfANestedAgentIsRefusedBeforeAnyRuleOrApproval() throws Exception {
        List<Map<String, Object>> tools = List.of(
            createSendMessageElement(),
            createTool("approval_1", "approval/v1/requestApproval", Map.of("formTitle", "Refund order 42")),
            createTool("mcpTools_1", "mcpClient/v1/mcpTools", Map.of()),
            createTool(
                "aiAgentUtils_1", "aiAgentUtils/v1/approvalToolGate", Map.of("name", "Gate"),
                Map.of("tools", List.of(createSendMessageElement()))));

        for (Map<String, Object> tool : tools) {
            String[] type = String.valueOf(tool.get("type"))
                .split("/");

            String componentName = type[0];
            String actionName = type[2];

            Map<String, String> refusals = Map.of(
                componentName, "Component '%s' is disabled by an administrator".formatted(componentName),
                componentName + "/" + actionName,
                "Action '%s' of component '%s' is disabled by an administrator".formatted(actionName, componentName));

            for (Map.Entry<String, String> refusal : refusals.entrySet()) {
                disabledActions.clear();
                disabledActions.add(refusal.getKey());

                assertDisabledToolIsRefused(tool, actionName, refusal.getValue());
            }
        }

        assertThat(remoteToolCalls).hasValue(0);
        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testToolsThatPauseOrStartRunsHaveNoPowerInANestedAgent() throws Exception {
        when(subflowAiAgentDataSource.resolveAgent(any(), any(), anyBoolean())).thenReturn(
            new ResolvedAiAgent("workflow-1", "Agent", "An agent"));
        when(subflowResolver.resolveSubflow(any(), any(), anyBoolean())).thenReturn(
            new Subflow("workflow1", "inputs"));
        when(subflowSyncExecutor.execute(any(), any(), any(), anyBoolean(), any(), any())).thenReturn("sub result");
        when(subflowSyncExecutor.getMaxParallelAgentSubflows()).thenReturn(5);

        List<ToolExpectation> toolExpectations = List.of(
            new ToolExpectation(
                createTool(
                    "aiAgentUtils_1", "aiAgentUtils/v1/approvalToolGate", Map.of("name", "Gate"),
                    Map.of("tools", List.of(createSendMessageElement()))),
                "An approval gate cannot be used by an agent that another agent calls",
                "An approval gate cannot be used by an agent that another agent calls"),
            new ToolExpectation(
                createTool("aiAgentUtils_1", "aiAgentUtils/v1/askUserQuestionTool", Map.of()),
                "The user cannot be asked questions in this context",
                "The user cannot be asked questions in this context"),
            new ToolExpectation(
                createTool("approval_1", "approval/v1/requestApproval", Map.of("formTitle", "Refund order 42")),
                APPROVAL_DENIAL, APPROVAL_DENIAL),
            new ToolExpectation(
                createTool("workflow_1", "workflow/v1/callAiAgent", Map.of("agentUuid", "agent-1", "message", "Hello")),
                "__BYTECHEF_TOOL_SUSPENDED__", "sub result"),
            new ToolExpectation(
                createTool("workflow_1", "workflow/v1/callWorkflow", Map.of("workflowUuid", "workflow-1")),
                "__BYTECHEF_TOOL_SUSPENDED__", "sub result"));

        for (ToolExpectation toolExpectation : toolExpectations) {
            for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
                for (int depth = 1; depth <= 3; depth++) {
                    ActionContextAware actionContext = createRunContext(false);

                    assertThat(
                        String.valueOf(runAgent(actionContext, depth, decisionFunction, toolExpectation.tool())))
                            .contains(toolExpectation.result());
                    assertThat(
                        String.valueOf(streamAgent(actionContext, depth, decisionFunction, toolExpectation.tool())))
                            .contains(toolExpectation.result());
                    assertThat(actionContext.getSuspend()).isNull();

                    verify(subflowSyncExecutor, never()).execute(any(), any(), any(), anyBoolean(), any(), any());
                }

                for (int depth = 1; depth <= 3; depth++) {
                    ActionContextAware actionContext = createRunContext(true);

                    assertThat(
                        String.valueOf(runAgent(actionContext, depth, decisionFunction, toolExpectation.tool())))
                            .contains(toolExpectation.editorResult());
                    assertThat(
                        String.valueOf(streamAgent(actionContext, depth, decisionFunction, toolExpectation.tool())))
                            .contains(toolExpectation.editorResult());
                    assertThat(actionContext.getSuspend()).isNull();
                }

                clearInvocations(subflowSyncExecutor);
            }
        }

        verifyNoInteractions(applicationEventPublisher);

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testARefusedApprovalOfANestedAgentKeepsTheResultsOfTheOtherTools() throws Exception {
        Map<String, Object> requestApprovalTool = createTool("approval_1", "approval/v1/requestApproval", Map.of());

        toolInputs.put(ToolNameUtils.getDefaultToolName("aiAgent", "aiAgent"), "{}");
        toolInputs.put(ToolNameUtils.getDefaultToolName("slack", "sendMessage"), "{}");

        for (int depth = 1; depth <= 3; depth++) {
            Parameters extensions = createExtensions(
                createSendMessageElement(), createAgentTool(depth, requestApprovalTool));

            ActionContextAware actionContext = createRunContext(false);

            assertThat(String.valueOf(runAgent(actionContext, null, extensions))).contains("sent", APPROVAL_DENIAL);
            assertThat(String.valueOf(streamAgent(actionContext, null, extensions))).contains("sent", APPROVAL_DENIAL);
            assertThat(actionContext.getSuspend()).isNull();
        }

        assertThat(sendMessageContexts).hasSize(6);
    }

    @Test
    void testARefusedApprovalOfANestedAgentKeepsItsOtherToolResults() throws Exception {
        toolInputs.put(ToolNameUtils.getDefaultToolName("approval", "requestApproval"), "{}");
        toolInputs.put(ToolNameUtils.getDefaultToolName("slack", "sendMessage"), "{}");

        Map<String, Object> nestedAgent = createTool(
            "aiAgent_0", "aiAgent/v1/aiAgent", AGENT_PARAMETERS,
            createClusterElements(
                createTool("approval_1", "approval/v1/requestApproval", Map.of()), createSendMessageElement()));

        for (int depth = 0; depth <= 2; depth++) {
            ActionContextAware actionContext = createRunContext(false);

            assertThat(String.valueOf(runAgent(actionContext, depth, null, nestedAgent)))
                .contains("sent", APPROVAL_DENIAL);
            assertThat(String.valueOf(streamAgent(actionContext, depth, null, nestedAgent)))
                .contains("sent", APPROVAL_DENIAL);
            assertThat(actionContext.getSuspend()).isNull();
        }

        assertThat(sendMessageContexts).hasSize(6);
    }

    @Test
    void testARefusedApprovalOfANestedAgentIsWrittenToTheLogs() throws Exception {
        toolInputs.put(
            ToolNameUtils.getDefaultToolName("approval", "requestApproval"),
            "{\"formDescription\": \"See https://example.com/order\"}");

        Map<String, Object> requestApprovalTool = createTool(
            "approval_1", "approval/v1/requestApproval", Map.of("respondents", List.of()));

        Logger logger = (Logger) LoggerFactory.getLogger(AbstractAiAgentChatAction.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            for (int depth = 1; depth <= 3; depth++) {
                clearInvocations(logFileStorage);
                listAppender.list.clear();

                ActionContextAware actionContext = createRunContext(false);

                runAgent(actionContext, depth, null, requestApprovalTool);

                assertThat(getLogEntries(actionContext))
                    .containsOnlyOnce("{\"error\":\"Nothing was approved")
                    .containsPattern(
                        "\\{\"error\":\"Nothing was approved[^\"]*\",\"toolName\":\"APPROVAL_REQUEST_APPROVAL\"}")
                    .doesNotContain("Who Can Answer");

                assertThat(listAppender.list).hasSize(1);

                ILoggingEvent loggingEvent = listAppender.list.getFirst();

                IThrowableProxy throwableProxy = loggingEvent.getThrowableProxy();

                assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
                assertThat(throwableProxy.getMessage()).contains("Who Can Answer lists nobody");
            }
        } finally {
            logger.detachAppender(listAppender);
        }
    }

    @Test
    void testARefusedApprovalOfANestedAgentThatRunsAfterItsGateWasApproved() throws Exception {
        Parameters extensions = createExtensions(
            createTool(
                "aiAgentUtils_1", "aiAgentUtils/v1/approvalToolGate", Map.of("name", "Gate"),
                Map.of(
                    "tools",
                    List.of(createAgentTool(1, createTool("approval_1", "approval/v1/requestApproval", Map.of()))))));

        ActionContextAware pausedContext = createRunContext(true);

        AgentActions agentActions = createAgentActions(null);

        agentActions.performFunction()
            .apply(
                ParametersFactory.create(AGENT_PARAMETERS), createComponentConnections(), extensions, pausedContext);

        ActionContext.Suspend suspend = Objects.requireNonNull(pausedContext.getSuspend());

        assertThat(nestedAgentContexts).isEmpty();

        for (boolean editorEnvironment : List.of(true, false)) {
            nestedAgentContexts.clear();

            ActionContextAware resumedContext = createRunContext(editorEnvironment);

            Object result = agentActions.resumePerformFunction()
                .apply(
                    ParametersFactory.create(AGENT_PARAMETERS), createComponentConnections(), extensions,
                    ParametersFactory.create(JsonUtils.readMap(JsonUtils.write(suspend.continueParameters()))),
                    ParametersFactory.create(Map.of("approved", true)), resumedContext);

            assertThat(String.valueOf(result)).contains("approvedByReviewer", APPROVAL_DENIAL);
            assertThat(nestedAgentContexts).hasSize(1);
            assertThat(resumedContext.getSuspend()).isNull();
        }
    }

    @Test
    void testAnApprovalRequestOfTheMainAgentThatCannotBeSentFailsTheRun() {
        Parameters extensions = createExtensions(createTool("approval_1", "approval/v1/requestApproval", Map.of()));

        assertThatThrownBy(() -> runAgent(createRunContext(false), null, extensions))
            .isInstanceOf(ToolSuspensionException.class);

        assertThatThrownBy(() -> streamAgent(createRunContext(false), null, extensions))
            .hasStackTraceContaining(ToolSuspensionException.class.getName());
    }

    @Test
    void testNestedAgentsOfEveryLevelKnowTheRunWithAndWithoutRules() throws Exception {
        for (Function<ToolCall, Decision> decisionFunction : createAllowingAndMissingRules()) {
            nestedAgentContexts.clear();

            assertThat(runAgent(createRunContext(false), 3, decisionFunction)).isEqualTo("sent");

            assertThat(nestedAgentContexts).hasSize(3);
            assertThat(nestedAgentContexts).allSatisfy(nestedAgentContext -> {
                JobContextAware jobContextAware = (JobContextAware) nestedAgentContext;

                ActionContextAware actionContextAware = (ActionContextAware) jobContextAware.toActionContext(
                    "component", 1, "action", null);

                assertThat(jobContextAware.getJobId()).isEqualTo(JOB_ID);
                assertThat(actionContextAware.getJobPrincipalId()).isEqualTo(JOB_PRINCIPAL_ID);
                assertThat(actionContextAware.getWorkflowId()).isEqualTo(WORKFLOW_ID);
            });
        }
    }

    @Test
    void testTheLogOfNestedAgentsHoldsNoCredentialsAndNoToolContext() throws Exception {
        for (boolean editorEnvironment : List.of(false, true)) {
            clearInvocations(editorLogFileStorage, logFileStorage);

            ActionContextAware actionContext = createRunContext(editorEnvironment);

            assertThat(String.valueOf(
                runAgent(actionContext, 2, toolCall -> new Decision.Allow()))).contains("sent");

            String logEntries = getLogEntries(actionContext);

            assertThat(logEntries.split("chatOptions")).hasSizeGreaterThan(3);
            assertThat(logEntries)
                .contains("test-model")
                .doesNotContain(MADE_UP_API_KEY, "toolContext");
        }
    }

    private static List<@Nullable Function<ToolCall, Decision>> createAllowingAndMissingRules() {
        return Arrays.asList(toolCall -> new Decision.Allow(), null);
    }

    private String getLogEntries(ActionContextAware actionContext) {
        ((LogEntryBufferAware) actionContext).flushLogEntries();

        return Stream.of(editorLogFileStorage, logFileStorage)
            .map(Mockito::mockingDetails)
            .map(MockingDetails::getInvocations)
            .flatMap(Collection::stream)
            .map(invocation -> Arrays.toString(invocation.getArguments()))
            .collect(Collectors.joining());
    }

    private List<String> getWorkspaceDirectories() throws IOException {
        try (Stream<Path> paths = Files.walk(workspaceBaseDirectory)) {
            return paths.map(path -> String.valueOf(workspaceBaseDirectory.relativize(path)))
                .filter(path -> path.endsWith("/default"))
                .toList();
        }
    }

    private void assertDisabledToolIsRefused(Map<String, Object> tool, String actionName, String refusal)
        throws Exception {

        Function<ToolCall, Decision> decisionFunction = toolCall -> actionName.equals(toolCall.toolName())
            ? requireApproval() : new Decision.Allow();

        for (Function<ToolCall, Decision> function : Arrays.asList(decisionFunction, null)) {
            for (boolean editorEnvironment : List.of(false, true)) {
                for (int depth = 1; depth <= 3; depth++) {
                    checkedToolCalls.clear();

                    ActionContextAware actionContext = createRunContext(editorEnvironment);

                    assertThat(String.valueOf(runAgent(actionContext, depth, function, tool)))
                        .contains(refusal)
                        .doesNotContain(APPROVAL_DENIAL);
                    assertThat(String.valueOf(streamAgent(actionContext, depth, function, tool)))
                        .contains(refusal)
                        .doesNotContain(APPROVAL_DENIAL);
                    assertThat(actionContext.getSuspend()).isNull();
                    assertThat(checkedToolCalls)
                        .extracting(ToolCall::toolName)
                        .doesNotContain(actionName);
                }
            }
        }
    }

    private static void assertSendMessageFacts(List<ToolCall> toolCalls) {
        List<ToolCall> sendMessageToolCalls = toolCalls.stream()
            .filter(AiAgentChatToolTest::isSendMessage)
            .toList();

        assertThat(sendMessageToolCalls).hasSize(1);

        ToolCall toolCall = sendMessageToolCalls.getFirst();

        assertThat(toolCall.componentName()).isEqualTo("slack");
        assertThat(toolCall.connectionId()).isEqualTo(CONNECTION_ID);
        assertThat(toolCall.approvedBy()).isNull();

        assertRunFacts(toolCall);
    }

    private static void assertRunFacts(ToolCall toolCall) {
        assertThat(toolCall.jobId()).isEqualTo(JOB_ID);
        assertThat(toolCall.taskExecutionId()).isEqualTo(TASK_EXECUTION_ID);
        assertThat(toolCall.jobPrincipalId()).isEqualTo(JOB_PRINCIPAL_ID);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(toolCall.workflowId()).isEqualTo(WORKFLOW_ID);
    }

    private static Map<String, Object> createTool(String name, String type, Map<String, ?> parameters) {
        return Map.of("name", name, "type", type, "parameters", parameters);
    }

    private static Map<String, Object> createTool(
        String name, String type, Map<String, ?> parameters, Map<String, ?> clusterElements) {

        return Map.of("name", name, "type", type, "parameters", parameters, "clusterElements", clusterElements);
    }

    private Object runAgent(
        ActionContextAware actionContext, int depth, @Nullable Function<ToolCall, Decision> decisionFunction)
        throws Exception {

        return runAgent(actionContext, depth, decisionFunction, createSendMessageElement());
    }

    private Object runAgent(
        ActionContextAware actionContext, int depth, @Nullable Function<ToolCall, Decision> decisionFunction,
        Map<String, Object> innermostTool) throws Exception {

        return runAgent(actionContext, decisionFunction, createExtensions(createAgentTool(depth, innermostTool)));
    }

    private Object runAgent(
        ActionContextAware actionContext, @Nullable Function<ToolCall, Decision> decisionFunction,
        Parameters extensions) throws Exception {

        AgentActions agentActions = createAgentActions(decisionFunction);

        return agentActions.performFunction()
            .apply(
                ParametersFactory.create(AGENT_PARAMETERS), createComponentConnections(), extensions, actionContext);
    }

    private List<Object> streamAgent(
        ActionContextAware actionContext, int depth, Function<ToolCall, Decision> decisionFunction) throws Exception {

        return streamAgent(actionContext, depth, decisionFunction, createSendMessageElement());
    }

    private List<Object> streamAgent(
        ActionContextAware actionContext, int depth, @Nullable Function<ToolCall, Decision> decisionFunction,
        Map<String, Object> innermostTool) throws Exception {

        return streamAgent(actionContext, decisionFunction, createExtensions(createAgentTool(depth, innermostTool)));
    }

    private List<Object> streamAgent(
        ActionContextAware actionContext, @Nullable Function<ToolCall, Decision> decisionFunction,
        Parameters extensions) throws Exception {

        AgentActions agentActions = createAgentActions(decisionFunction);

        SseEmitterHandler sseEmitterHandler = agentActions.streamPerformFunction()
            .apply(
                ParametersFactory.create(AGENT_PARAMETERS), createComponentConnections(), extensions, actionContext);

        CollectingSseEmitter collectingSseEmitter = new CollectingSseEmitter();

        sseEmitterHandler.handle(collectingSseEmitter);

        assertThat(collectingSseEmitter.completed.await(30, TimeUnit.SECONDS)).isTrue();
        assertThat(collectingSseEmitter.failure.get()).isNull();

        return collectingSseEmitter.events;
    }

    private AgentActions createAgentActions(@Nullable Function<ToolCall, Decision> decisionFunction) {
        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        ClusterElementDefinitionServiceImpl clusterElementDefinitionService = new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(createComponentVisibilityProvider()), mock());

        AiAgentToolFacade aiAgentToolFacade = new AiAgentToolFacade(
            clusterElementDefinitionService,
            SpelEvaluator.builder()
                .build());

        List<ComponentRuleEnforcer> componentRuleEnforcers =
            decisionFunction == null ? List.of() : List.of(createComponentRuleEnforcer(decisionFunction));

        ActionDefinition actionDefinition = AiAgentChatAction.of(
            aiAgentToolFacade, clusterElementDefinitionService, createToolCallingManagerFactory(),
            componentRuleEnforcers);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionDefinition observedActionDefinition = mock(ActionDefinition.class);
        MultipleConnectionsPerformFunction observedPerformFunction = (
            inputParameters, componentConnections, extensions, nestedAgentContext) -> {

            nestedAgentContexts.add(nestedAgentContext);

            return performFunction.apply(inputParameters, componentConnections, extensions, nestedAgentContext);
        };

        doReturn(Optional.of(observedPerformFunction)).when(observedActionDefinition)
            .getPerform();

        mockComponent(componentDefinitionRegistry, "aiAgent", AiAgentChatTool.of(observedActionDefinition));
        mockComponent(componentDefinitionRegistry, "slack", createSendMessageTool());
        mockComponent(componentDefinitionRegistry, "mcpClient", createMcpTools());

        PolyglotEngine polyglotEngine = new PolyglotEngine(createApplicationContext(componentDefinitionRegistry));

        mockComponent(componentDefinitionRegistry, "script", ScriptJavaScriptTool.of(polyglotEngine));
        mockAiAgentUtilsComponent(
            componentDefinitionRegistry, aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers,
            polyglotEngine);
        mockComponent(
            componentDefinitionRegistry, "approval",
            RequestApprovalApprovalTool.of(clusterElementDefinitionService));
        mockComponent(
            componentDefinitionRegistry, "workflow",
            WorkflowCallAiAgentTool.of(subflowAiAgentDataSource, subflowResolver, subflowSyncExecutor),
            WorkflowCallWorkflowTool.of(mock(), subflowResolver, subflowSyncExecutor));
        mockComponent(
            componentDefinitionRegistry, "testModel",
            ComponentDsl.<ModelFunction>clusterElement("model")
                .type(ModelFunction.MODEL)
                .object(
                    () -> (inputParameters, connectionParameters, responseFormatRequired) -> new ToolCallingModel(
                        toolInputs)));

        ActionDefinition streamActionDefinition = AiAgentStreamChatAction.of(
            aiAgentToolFacade, clusterElementDefinitionService, createToolCallingManagerFactory(),
            componentRuleEnforcers);

        MultipleConnectionsStreamPerformFunction streamPerformFunction =
            (MultipleConnectionsStreamPerformFunction) streamActionDefinition.getPerform()
                .orElseThrow();

        MultipleConnectionsResumePerformFunction resumePerformFunction =
            (MultipleConnectionsResumePerformFunction) actionDefinition.getResumePerform()
                .orElseThrow();

        return new AgentActions(performFunction, resumePerformFunction, streamPerformFunction);
    }

    private void mockAiAgentUtilsComponent(
        ComponentDefinitionRegistry componentDefinitionRegistry, AiAgentToolFacade aiAgentToolFacade,
        ClusterElementDefinitionService clusterElementDefinitionService,
        List<ComponentRuleEnforcer> componentRuleEnforcers, PolyglotEngine polyglotEngine) {

        AiAgentUtilsApprovalToolGate approvalToolGate = new AiAgentUtilsApprovalToolGate(
            new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers),
            clusterElementDefinitionService);
        AiAgentUtilsAutoMemoryTool autoMemoryTool = new AiAgentUtilsAutoMemoryTool(
            aiAutoMemoryService, projectDeploymentService, projectService, mock(ProjectWorkflowService.class));
        AiAgentUtilsListDirectoryTool listDirectoryTool = new AiAgentUtilsListDirectoryTool(
            new AgentWorkspaceResolver(workspaceBaseDirectory));
        AiAgentUtilsSkillsTool skillsTool = new AiAgentUtilsSkillsTool(aiSkillFacade, polyglotEngine);
        AiAgentUtilsTaskTool taskTool = new AiAgentUtilsTaskTool(
            aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers);

        mockComponent(
            componentDefinitionRegistry, "aiAgentUtils", approvalToolGate.clusterElementDefinition,
            AiAgentUtilsAskUserQuestionTool.of(clusterElementDefinitionService, mock(), mock()),
            autoMemoryTool.clusterElementDefinition, listDirectoryTool.clusterElementDefinition,
            skillsTool.getClusterElementDefinition(), taskTool.clusterElementDefinition);
    }

    private ApplicationContext createApplicationContext(ComponentDefinitionRegistry componentDefinitionRegistry) {
        ModifiableActionDefinition pauseActionDefinition = createPauseAction();

        ModifiableComponentDefinition waitComponentDefinition = ComponentDsl.component("wait")
            .title("Wait")
            .actions(pauseActionDefinition);

        doReturn(pauseActionDefinition).when(componentDefinitionRegistry)
            .getActionDefinition("wait", 1, "pause");

        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

        when(componentDefinitionService.getComponentDefinition("wait", null)).thenReturn(
            new ComponentDefinition(waitComponentDefinition));

        ApplicationContext applicationContext = mock(ApplicationContext.class);

        when(applicationContext.getBean(ActionDefinitionService.class)).thenReturn(
            new ActionDefinitionServiceImpl(componentDefinitionRegistry, contextFactory, List.of()));
        when(applicationContext.getBean(ComponentDefinitionService.class)).thenReturn(componentDefinitionService);

        return applicationContext;
    }

    private ModifiableActionDefinition createPauseAction() {
        PerformFunction performFunction = (inputParameters, connectionParameters, context) -> {
            pauseContexts.add((ActionContextAware) context);

            context.event(event -> event.publishActionProgressEvent(50));
            context.suspend(new ActionContext.Suspend(Map.of(), null));

            return null;
        };

        return ComponentDsl.action("pause")
            .title("Pause")
            .perform(performFunction);
    }

    private ClusterElementDefinition<ToolCallbackProviderFunction> createMcpTools() {
        ToolDefinition toolDefinition = ToolDefinition.builder()
            .name("remoteSearch")
            .inputSchema("{}")
            .build();

        ToolCallback toolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                remoteToolCalls.incrementAndGet();

                return "found";
            }
        };

        return ComponentDsl.<ToolCallbackProviderFunction>clusterElement("mcpTools")
            .type(BaseToolFunction.TOOLS)
            .object(() -> (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(toolCallback));
    }

    private static Map<String, ComponentConnection> createComponentConnections() {
        return Map.of(
            "model_1", new ComponentConnection("testModel", 1, 1L, Map.of(), null),
            "slack_1", new ComponentConnection("slack", 1, CONNECTION_ID, Map.of(), null),
            "wait_connection", new ComponentConnection("wait", 1, 7L, Map.of(), null));
    }

    @SafeVarargs
    private static Parameters createExtensions(Map<String, Object>... tools) {
        return ParametersFactory.create(Map.of("clusterElements", createClusterElements(tools)));
    }

    private static Map<String, Object> createAgentTool(int depth, Map<String, Object> innermostTool) {
        Map<String, Object> tool = innermostTool;

        for (int level = depth; level > 0; level--) {
            tool = createTool("aiAgent_" + level, "aiAgent/v1/aiAgent", AGENT_PARAMETERS, createClusterElements(tool));
        }

        return tool;
    }

    private static Map<String, Object> createSendMessageElement() {
        return createTool("slack_1", "slack/v1/sendMessage", Map.of());
    }

    private Map<String, Object> createTaskTool(Map<String, Object> subagentTool) {
        toolInputs.put(
            "Task", "{\"description\": \"Send it\", \"prompt\": \"Send it\", \"subagent_type\": \"Sender\"}");

        Map<String, Object> subagent = createTool(
            "subagentTool_1", "aiAgentUtils/v1/subagentTool",
            Map.of("description", "Sends messages", "instructions", "Send it", "subagentName", "Sender"),
            createClusterElements(subagentTool));

        return createTool(
            "taskTool_1", "aiAgentUtils/v1/taskTool", Map.of(), Map.of("subagent", List.of(subagent)));
    }

    private static Map<String, Object> createScriptTool(String script) {
        return Map.of(
            "name", "script_1", "type", "script/v1/javaScript", "parameters",
            Map.of("input", Map.of("name", "John"), "script", script), "connections",
            Map.of("wait_connection", Map.of("componentName", "wait", "componentVersion", 1)));
    }

    private Map<String, Object> createSkillsTool() throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            Map<String, String> entries = Map.of(
                "refunds/SKILL.md", "---\nname: refunds\ndescription: Refunds an order\n---\n\nRun the script.",
                "refunds/scripts/pause.js",
                "function perform(input, context) { return context.component.wait.pause({}); }");

            for (Map.Entry<String, String> entry : entries.entrySet()) {
                String content = entry.getValue();

                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }
        }

        when(aiSkillFacade.getAiSkillDownload(SKILL_ID)).thenReturn(byteArrayOutputStream.toByteArray());

        toolInputs.put("refunds_pause", "{\"input\": {}}");

        return createTool("skillsTool_1", "aiAgentUtils/v1/skillsTool", Map.of("skills", List.of(SKILL_ID)));
    }

    private ComponentRuleEnforcer createComponentRuleEnforcer(Function<ToolCall, Decision> decisionFunction) {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any())).thenAnswer(invocation -> {
            ToolCall toolCall = invocation.getArgument(0);

            checkedToolCalls.add(toolCall);

            return decisionFunction.apply(toolCall);
        });
        when(componentRuleEnforcer.recordAfterCall(any(), any())).thenAnswer(invocation -> {
            recordedToolCalls.add(invocation.getArgument(0));

            return List.of();
        });

        return componentRuleEnforcer;
    }

    private ClusterElementDefinition<ToolFunction> createSendMessageTool() {
        return ComponentDsl.<ToolFunction>clusterElement("sendMessage")
            .description("Send a message")
            .type(BaseToolFunction.TOOLS)
            .object(() -> (inputParameters, connectionParameters, context) -> {
                sendMessageContexts.add(context);

                return "sent";
            });
    }

    @SafeVarargs
    private static Map<String, Object> createClusterElements(Map<String, Object>... tools) {
        return Map.of(
            "model", Map.of("name", "model_1", "type", "testModel/v1/model", "parameters", Map.of()),
            "tools", List.of(tools));
    }

    private ComponentVisibilityProvider createComponentVisibilityProvider() {
        return new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return !disabledActions.contains(componentName);
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return isVisible(componentName) && !disabledActions.contains(componentName + "/" + actionName);
            }
        };
    }

    private ContextFactory createContextFactory() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl("https://example.com");

        return new ContextFactoryImpl(
            mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class),
            mock(DataStorage.class), editorLogFileStorage, mock(EditorTempFileStorage.class),
            applicationEventPublisher, mock(), logFileStorage,
            mock(TempFileStorage.class), mock(Tracer.class, RETURNS_DEEP_STUBS), mock(TriggerLogFileStorage.class));
    }

    private ActionContextAware createRunContext(boolean editorEnvironment) {
        return (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", editorEnvironment ? null : JOB_PRINCIPAL_ID, null, JOB_ID, TASK_EXECUTION_ID,
            WORKFLOW_ID, null, 2L, editorEnvironment ? null : PlatformType.AUTOMATION, editorEnvironment,
            editorEnvironment);
    }

    private static AgentToolCallingManagerFactory createToolCallingManagerFactory() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        ToolCallbackResolver toolCallbackResolver = new DelegatingToolCallbackResolver(List.of());

        beanFactory.registerSingleton("toolCallbackResolver", toolCallbackResolver);

        return new AgentToolCallingManagerFactoryImpl(
            DefaultToolCallingManager.builder()
                .toolCallbackResolver(toolCallbackResolver)
                .build(),
            beanFactory.getBeanProvider(ObservationRegistry.class),
            beanFactory.getBeanProvider(ToolCallingObservationConvention.class),
            beanFactory.getBeanProvider(ToolCallbackResolver.class),
            beanFactory.getBeanProvider(ToolExecutionExceptionProcessor.class));
    }

    private static boolean isSendMessage(ToolCall toolCall) {
        return "sendMessage".equals(toolCall.toolName());
    }

    private static void mockComponent(
        ComponentDefinitionRegistry componentDefinitionRegistry, String componentName,
        ClusterElementDefinition<?>... clusterElementDefinitions) {

        ModifiableComponentDefinition componentDefinition = ComponentDsl.component(componentName)
            .title(componentName)
            .clusterElements(clusterElementDefinitions);

        when(componentDefinitionRegistry.getComponentDefinition(componentName, 1)).thenReturn(componentDefinition);
    }

    private static Decision requireApprovalOfSendMessage(ToolCall toolCall) {
        if (!isSendMessage(toolCall)) {
            return new Decision.Allow();
        }

        return requireApproval();
    }

    private static Decision requireApproval() {
        return new Decision.RequireApproval(
            List.of(7L), "Approve tool call", "Requires approval", Instant.now()
                .plusSeconds(60),
            List.of(), List.of(), null, null);
    }

    @Test
    void testEveryAgentCallHasItsOwnIdempotencyKey() throws Exception {
        for (ClusterElementContext clusterElementContext : List.of(
            mock(ClusterElementContext.class), mock(ClusterElementContextAware.class))) {

            performWith(clusterElementContext);

            ActionContext firstActionContext = performedContext.get();

            performWith(clusterElementContext);

            ActionContext secondActionContext = performedContext.get();

            String idempotencyKey = firstActionContext.getIdempotencyKey();
            String operationIdempotencyKey = firstActionContext.getIdempotencyKey("a");

            assertThat(idempotencyKey).isNotBlank()
                .isEqualTo(firstActionContext.getIdempotencyKey())
                .isNotEqualTo(secondActionContext.getIdempotencyKey());
            assertThat(operationIdempotencyKey).isEqualTo(firstActionContext.getIdempotencyKey("a"))
                .isNotEqualTo(idempotencyKey)
                .isNotEqualTo(firstActionContext.getIdempotencyKey("b"))
                .isNotEqualTo(secondActionContext.getIdempotencyKey("a"));
        }
    }

    private void performWith(ClusterElementContext context) throws Exception {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> {

            performedContext.set(actionContext);

            return null;
        };

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        toolFunction.apply(mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), context);
    }

    private record AgentActions(
        MultipleConnectionsPerformFunction performFunction,
        MultipleConnectionsResumePerformFunction resumePerformFunction,
        MultipleConnectionsStreamPerformFunction streamPerformFunction) {
    }

    private record ToolExpectation(Map<String, Object> tool, String result, String editorResult) {
    }

    private static final class CollectingSseEmitter implements SseEmitter {

        private final CountDownLatch completed = new CountDownLatch(1);
        private final List<Object> events = new CopyOnWriteArrayList<>();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private final List<Runnable> timeoutListeners = new ArrayList<>();

        @Override
        public void addTimeoutListener(Runnable timeoutListener) {
            timeoutListeners.add(timeoutListener);
        }

        @Override
        public void complete() {
            completed.countDown();
        }

        @Override
        public void error(Throwable throwable) {
            failure.set(throwable);

            completed.countDown();
        }

        @Override
        public void send(Object data) {
            events.add(data);
        }
    }

    private static final class ToolCallingModel implements ChatModel {

        private final Map<String, String> toolInputs;

        private ToolCallingModel(Map<String, String> toolInputs) {
            this.toolInputs = toolInputs;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();

            if (messages.getLast() instanceof ToolResponseMessage toolResponseMessage) {
                List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

                String text = toolResponses.stream()
                    .map(ToolResponseMessage.ToolResponse::responseData)
                    .map(ToolCallingModel::toText)
                    .collect(Collectors.joining(" "));

                return createResponse(new AssistantMessage(text));
            }

            ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
                prompt.getOptions());

            List<ToolCallback> toolCallbacks = Objects.requireNonNull(toolCallingChatOptions.getToolCallbacks());

            List<String> toolNames = toolCallbacks.stream()
                .map(ToolCallback::getToolDefinition)
                .map(ToolDefinition::name)
                .toList();

            List<String> calledToolNames = toolNames.stream()
                .filter(toolInputs::containsKey)
                .toList();

            if (calledToolNames.isEmpty()) {
                calledToolNames = List.of(toolNames.getFirst());
            }

            return createResponse(
                AssistantMessage.builder()
                    .content("")
                    .toolCalls(
                        calledToolNames.stream()
                            .map(toolName -> new AssistantMessage.ToolCall(
                                "call_" + toolName, "function", toolName,
                                toolInputs.getOrDefault(toolName, TOOL_INPUT)))
                            .toList())
                    .build());
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.just(call(prompt));
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return OpenAiChatOptions.builder()
                .apiKey(MADE_UP_API_KEY)
                .model("test-model")
                .build();
        }

        private static ChatResponse createResponse(AssistantMessage assistantMessage) {
            return ChatResponse.builder()
                .generations(List.of(new Generation(assistantMessage)))
                .build();
        }

        private static String toText(String responseData) {
            return responseData.replace("\"", "");
        }
    }
}
