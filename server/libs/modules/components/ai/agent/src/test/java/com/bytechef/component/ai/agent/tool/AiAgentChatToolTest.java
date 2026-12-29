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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.ai.agent.action.AiAgentChatAction;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsApprovalToolGate;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsAskUserQuestionTool;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.approval.cluster.tool.RequestApprovalApprovalTool;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.workflow.cluster.WorkflowCallAiAgentTool;
import com.bytechef.component.workflow.cluster.WorkflowCallWorkflowTool;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.context.ContextFactoryImpl;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionServiceImpl;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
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
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentChatToolTest {

    private static final long CONNECTION_ID = 42L;
    private static final long JOB_ID = 200L;
    private static final long JOB_PRINCIPAL_ID = 5L;
    private static final String MADE_UP_API_KEY = "made-up-api-key-for-this-test";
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

    private final List<ToolCall> checkedToolCalls = new ArrayList<>();
    private final List<ToolCall> recordedToolCalls = new ArrayList<>();
    private final List<ClusterElementContext> sendMessageContexts = new ArrayList<>();
    private final EditorLogFileStorage editorLogFileStorage = mock(EditorLogFileStorage.class);
    private final LogFileStorage logFileStorage = mock(LogFileStorage.class);
    private final ContextFactory contextFactory = createContextFactory();
    private final List<ActionContext> nestedAgentContexts = new ArrayList<>();
    private final AtomicReference<ActionContext> performedContext = new AtomicReference<>();
    private final SubflowResolver subflowResolver = mock(SubflowResolver.class);
    private final SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

    @Test
    void testNestedAgentContextKeepsTheParentJobReachable() throws Exception {
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);
        ActionContext parentJobActionContext = mock(ActionContext.class);

        when(clusterElementContext.getEnvironmentId()).thenReturn(2L);
        when(clusterElementContext.toActionContext("component", 1, "action", null))
            .thenReturn(parentJobActionContext);

        performWith(clusterElementContext);

        assertThat(performedContext.get()).isInstanceOf(JobContextAware.class);

        JobContextAware jobContextAware = (JobContextAware) performedContext.get();

        assertThat(jobContextAware.getEnvironmentId()).isEqualTo(2L);
        assertThat(jobContextAware.toActionContext("component", 1, "action", null)).isSameAs(parentJobActionContext);
    }

    @Test
    void testSecondAgentCallInARoundAppendsToTheBatch() throws Exception {
        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();
        ActionContext parentJobActionContext = mock(ActionContext.class, withSettings().extraInterfaces(
            ActionContextAware.class));

        when(((ActionContextAware) parentJobActionContext).getSuspend()).thenAnswer(invocation -> suspendRef.get());
        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(parentJobActionContext)
            .suspend(any());

        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.toActionContext("workflow", 1, "callWorkflow", null))
            .thenReturn(parentJobActionContext);

        // the nested agent's sub-workflow tool registers into the parent job's suspend, which must stay open for
        // the next agent call of the same round
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> {

            ActionContext parentContext = ((JobContextAware) actionContext)
                .toActionContext("workflow", 1, "callWorkflow", null);
            ActionContextAware parentAware = (ActionContextAware) parentContext;
            Map<String, Object> continueParameters = new HashMap<>();
            List<String> markers = new ArrayList<>();
            String marker = ToolSuspension.newSuspendedToolResult();

            ActionContext.Suspend suspend = parentAware.getSuspend();

            if (suspend != null) {
                continueParameters.putAll(suspend.continueParameters());
                markers.addAll(ToolSuspension.getSuspendedToolResults(suspend));
            }

            markers.add(marker);

            continueParameters.put("__BYTECHEF_SUBFLOW_RESUME__", true);
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, markers);

            parentContext.suspend(new ActionContext.Suspend(continueParameters, null));

            return marker;
        };

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        Object first = toolFunction.apply(
            mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), clusterElementContext);
        Object second = toolFunction.apply(
            mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), clusterElementContext);

        assertThat(ToolSuspension.getSuspendedToolResults(suspendRef.get())).containsExactly(
            (String) first, (String) second);
        assertThat(ToolSuspension.isSubflowBatch(suspendRef.get())).isTrue();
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
    void testAToolTwoLevelsDownIsCheckedWithTheFactsOfTheRun() throws Exception {
        assertThat(runAgent(createRunContext(false), 2, toolCall -> new Decision.Allow())).isEqualTo("sent");

        assertThat(checkedToolCalls).hasSize(3);
        assertThat(checkedToolCalls).allSatisfy(toolCall -> {
            assertThat(toolCall.jobId()).isEqualTo(JOB_ID);
            assertThat(toolCall.taskExecutionId()).isEqualTo(TASK_EXECUTION_ID);
            assertThat(toolCall.jobPrincipalId()).isEqualTo(JOB_PRINCIPAL_ID);
            assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
            assertThat(toolCall.workflowId()).isEqualTo(WORKFLOW_ID);
        });

        assertSendMessageFacts(checkedToolCalls);
    }

    @Test
    void testABlockedToolOfANestedAgentDoesNotRun() throws Exception {
        for (int depth = 1; depth <= 2; depth++) {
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
        for (int depth = 1; depth <= 2; depth++) {
            ActionContextAware actionContext = createRunContext(false);

            Object result = runAgent(actionContext, depth, AiAgentChatToolTest::requireApprovalOfSendMessage);

            assertThat(String.valueOf(result)).contains("a subagent cannot pause for an approval");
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

            assertThat(String.valueOf(result)).contains("a subagent cannot pause for an approval");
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
    void testRulesGiveNoNewPowersToTheToolsThatPauseOrStartRuns() throws Exception {
        Map<String, Object> sendMessageTool = createTool("slack_1", "slack/v1/sendMessage", Map.of());

        Map<String, Object> approvalToolGate = new HashMap<>(
            createTool("aiAgentUtils_1", "aiAgentUtils/v1/approvalToolGate", Map.of("name", "Gate")));

        approvalToolGate.put("clusterElements", Map.of("tools", List.of(sendMessageTool)));

        List<Map<String, Object>> tools = List.of(
            approvalToolGate,
            createTool("aiAgentUtils_1", "aiAgentUtils/v1/askUserQuestionTool", Map.of()),
            createTool("approval_1", "approval/v1/requestApproval", Map.of("formTitle", "Refund order 42")),
            createTool("workflow_1", "workflow/v1/callAiAgent", Map.of("agentUuid", "agent-1", "message", "Hello")),
            createTool("workflow_1", "workflow/v1/callWorkflow", Map.of("workflowUuid", "workflow-1")));

        for (Map<String, Object> tool : tools) {
            for (boolean editorEnvironment : List.of(false, true)) {
                for (int depth = 1; depth <= 2; depth++) {
                    ToolOutcome outcomeWithoutRules = getToolOutcome(editorEnvironment, depth, null, tool);
                    ToolOutcome outcomeWithRules = getToolOutcome(
                        editorEnvironment, depth, toolCall -> new Decision.Allow(), tool);

                    assertThat(outcomeWithRules)
                        .as("%s, editor run %s, depth %s", tool.get("type"), editorEnvironment, depth)
                        .isEqualTo(outcomeWithoutRules);
                    assertThat(outcomeWithRules.suspended()).isFalse();
                }
            }
        }

        assertThat(sendMessageContexts).isEmpty();
    }

    @Test
    void testWithoutRulesAnAgentTwoLevelsDownKeepsAContextWithoutTheRun() throws Exception {
        assertThat(runAgent(createRunContext(false), 2, null)).isEqualTo("sent");

        assertThat(nestedAgentContexts).hasSize(2);
        assertThat(((JobContextAware) nestedAgentContexts.getFirst()).getJobId()).isEqualTo(JOB_ID);
        assertThat(((JobContextAware) nestedAgentContexts.getLast()).getJobId()).isNull();
    }

    @Test
    void testTheLogOfNestedAgentsHoldsNoCredentialsAndNoToolContext() throws Exception {
        for (boolean editorEnvironment : List.of(false, true)) {
            clearInvocations(editorLogFileStorage, logFileStorage);

            ActionContextAware actionContext = createRunContext(editorEnvironment);

            assertThat(runAgent(actionContext, 2, toolCall -> new Decision.Allow()).toString()).contains("sent");

            ((LogEntryBufferAware) actionContext).flushLogEntries();

            String logEntries = Stream.of(editorLogFileStorage, logFileStorage)
                .map(Mockito::mockingDetails)
                .flatMap(mockingDetails -> mockingDetails.getInvocations()
                    .stream())
                .map(invocation -> Arrays.toString(invocation.getArguments()))
                .collect(Collectors.joining());

            assertThat(logEntries.split("chatOptions")).hasSizeGreaterThan(3);
            assertThat(logEntries)
                .contains("test-model")
                .doesNotContain(MADE_UP_API_KEY, "toolContext");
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
        assertThat(toolCall.jobId()).isEqualTo(JOB_ID);
        assertThat(toolCall.taskExecutionId()).isEqualTo(TASK_EXECUTION_ID);
        assertThat(toolCall.jobPrincipalId()).isEqualTo(JOB_PRINCIPAL_ID);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(toolCall.workflowId()).isEqualTo(WORKFLOW_ID);
        assertThat(toolCall.approvedBy()).isNull();
    }

    private static Map<String, Object> createTool(String name, String type, Map<String, ?> parameters) {
        return Map.of("name", name, "type", type, "parameters", parameters);
    }

    private ToolOutcome getToolOutcome(
        boolean editorEnvironment, int depth, @Nullable Function<ToolCall, Decision> decisionFunction,
        Map<String, Object> tool) {

        clearInvocations(subflowResolver, subflowSyncExecutor);

        ActionContextAware actionContext = createRunContext(editorEnvironment);

        String result;

        try {
            result = String.valueOf(runAgent(actionContext, depth, decisionFunction, tool));
        } catch (Exception exception) {
            result = String.valueOf(exception);
        }

        List<String> subflowInvocations = Stream.of(subflowResolver, subflowSyncExecutor)
            .map(Mockito::mockingDetails)
            .flatMap(mockingDetails -> mockingDetails.getInvocations()
                .stream())
            .map(invocation -> invocation.getMethod()
                .getName() + Arrays.toString(invocation.getArguments()))
            .toList();

        return new ToolOutcome(result, actionContext.getSuspend() != null, subflowInvocations);
    }

    private Object runAgent(
        ActionContextAware actionContext, int depth, @Nullable Function<ToolCall, Decision> decisionFunction)
        throws Exception {

        return runAgent(
            actionContext, depth, decisionFunction, createTool("slack_1", "slack/v1/sendMessage", Map.of()));
    }

    private Object runAgent(
        ActionContextAware actionContext, int depth, @Nullable Function<ToolCall, Decision> decisionFunction,
        Map<String, Object> innermostTool) throws Exception {

        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        ClusterElementDefinitionServiceImpl clusterElementDefinitionService = new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(), mock());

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

        AiAgentUtilsApprovalToolGate approvalToolGate = new AiAgentUtilsApprovalToolGate(
            new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers),
            clusterElementDefinitionService);

        mockComponent(
            componentDefinitionRegistry, "aiAgentUtils", approvalToolGate.clusterElementDefinition,
            AiAgentUtilsAskUserQuestionTool.of(clusterElementDefinitionService, mock(), mock()));
        mockComponent(
            componentDefinitionRegistry, "approval",
            RequestApprovalApprovalTool.of(clusterElementDefinitionService));
        mockComponent(
            componentDefinitionRegistry, "workflow",
            WorkflowCallAiAgentTool.of(mock(), subflowResolver, subflowSyncExecutor),
            WorkflowCallWorkflowTool.of(mock(), subflowResolver, subflowSyncExecutor));
        mockComponent(
            componentDefinitionRegistry, "testModel",
            ComponentDsl.<ModelFunction>clusterElement("model")
                .type(ModelFunction.MODEL)
                .object(
                    () -> (inputParameters, connectionParameters, responseFormatRequired) -> new ToolCallingModel()));

        Map<String, Object> tool = innermostTool;

        for (int level = depth; level > 0; level--) {
            tool = Map.of(
                "name", "aiAgent_" + level, "type", "aiAgent/v1/aiAgent",
                "parameters", Map.of("format", "SIMPLE", "userPrompt", "Send it"),
                "clusterElements", createClusterElements(tool));
        }

        return performFunction.apply(
            ParametersFactory.create(Map.of("format", "SIMPLE", "userPrompt", "Send it")),
            Map.of(
                "model_1", new ComponentConnection("testModel", 1, 1L, Map.of(), null),
                "slack_1", new ComponentConnection("slack", 1, CONNECTION_ID, Map.of(), null)),
            ParametersFactory.create(Map.of("clusterElements", createClusterElements(tool))), actionContext);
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

    private static Map<String, Object> createClusterElements(Map<String, Object> tool) {
        return Map.of(
            "model", Map.of("name", "model_1", "type", "testModel/v1/model", "parameters", Map.of()),
            "tools", List.of(tool));
    }

    private ContextFactory createContextFactory() {
        return new ContextFactoryImpl(
            mock(ApplicationContext.class), mock(ApplicationProperties.class), mock(CacheManager.class),
            mock(DataStorage.class), editorLogFileStorage, mock(EditorTempFileStorage.class),
            mock(ApplicationEventPublisher.class), mock(), logFileStorage,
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

        ComponentDefinition componentDefinition = ComponentDsl.component(componentName)
            .title(componentName)
            .clusterElements(clusterElementDefinitions);

        when(componentDefinitionRegistry.getComponentDefinition(componentName, 1)).thenReturn(componentDefinition);
    }

    private static Decision requireApprovalOfSendMessage(ToolCall toolCall) {
        if (!isSendMessage(toolCall)) {
            return new Decision.Allow();
        }

        return new Decision.RequireApproval(
            List.of(7L), "Approve tool call", "Requires approval", Instant.now()
                .plusSeconds(60),
            List.of(), List.of(), null, null);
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

    private record ToolOutcome(String result, boolean suspended, List<String> subflowInvocations) {
    }

    private static final class ToolCallingModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();

            if (messages.getLast() instanceof ToolResponseMessage toolResponseMessage) {
                List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

                ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

                return createResponse(new AssistantMessage(toText(toolResponse.responseData())));
            }

            ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
                prompt.getOptions());

            List<ToolCallback> toolCallbacks = Objects.requireNonNull(toolCallingChatOptions.getToolCallbacks());

            ToolCallback toolCallback = toolCallbacks.getFirst();

            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            return createResponse(
                AssistantMessage.builder()
                    .content("")
                    .toolCalls(
                        List.of(new AssistantMessage.ToolCall("call_1", "function", toolDefinition.name(), TOOL_INPUT)))
                    .build());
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
