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

package com.bytechef.component.ai.agent.spring.action;

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.DEFAULT_MAX_AGENT_RUNS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.MAX_AGENT_RUNS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.ATTACHMENTS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER_PROMPT;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.RUN;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.STREAM_RUN;
import static com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction.GUARDRAILS;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.component.ai.agent.action.AbstractAiAgentChatAction;
import com.bytechef.component.ai.agent.action.AiAgentStreamChatAction;
import com.bytechef.component.ai.agent.action.AiAgentStreamChatAction.TurnTextSeparator;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphChatModel;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphFactory;
import com.bytechef.component.ai.agent.spring.graph.AgentRunCheckpoint;
import com.bytechef.component.ai.agent.spring.graph.AgentRunJournal;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState;
import com.bytechef.component.ai.agent.spring.graph.GuardrailResult;
import com.bytechef.component.ai.agent.spring.graph.GuardrailSides;
import com.bytechef.component.ai.agent.spring.graph.MediaAttachingChatModel;
import com.bytechef.component.ai.agent.spring.graph.MemberAgent;
import com.bytechef.component.ai.agent.spring.graph.MemberAgentFactory;
import com.bytechef.component.ai.agent.spring.graph.MemberExpressionResolver;
import com.bytechef.component.ai.agent.spring.graph.MemberOutputs;
import com.bytechef.component.ai.agent.spring.graph.MemberPosition;
import com.bytechef.component.ai.agent.spring.graph.MemberRunObserver;
import com.bytechef.component.ai.agent.spring.graph.ReplyStream;
import com.bytechef.component.ai.agent.spring.graph.ReplyStreamingChatModel;
import com.bytechef.component.ai.agent.spring.graph.RunFiles;
import com.bytechef.component.ai.agent.spring.graph.ThreadBoundContext;
import com.bytechef.component.ai.agent.spring.tool.SpringAgentTool;
import com.bytechef.component.ai.agent.tool.AgentToolCallingManagerFactory;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.NestedAgentSuspension;
import com.bytechef.component.ai.agent.tool.ResumedTurn;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.component.ai.llm.tool.AgentToolPause;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.ai.tool.AiAgentToolContext.SseTransport;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.AbstractActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.content.Media;

/**
 * Runs the agents of the container as one task.
 *
 * @author Ivica Cardic
 */
public class SpringAgentRunAction extends AbstractAiAgentChatAction {

    private static final String APPROVAL = "approval";
    private static final String APPROVAL_TOOL_GATE = "approvalToolGate";
    private static final String ASK_USER_QUESTION_TOOL = "askUserQuestionTool";
    private static final String REQUEST_APPROVAL = "requestApproval";

    private final Evaluator evaluator;

    public static ActionDefinition of(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        SpringAgentRunAction springAgentRunAction = new SpringAgentRunAction(
            aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory, componentRuleEnforcers,
            evaluator);

        return springAgentRunAction.build();
    }

    public static ActionDefinition streamOf(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        SpringAgentRunAction springAgentRunAction = new SpringAgentRunAction(
            aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory, componentRuleEnforcers,
            evaluator);

        return springAgentRunAction.buildStream();
    }

    public static ClusterElementDefinition<MultipleConnectionsToolFunction> toolOf(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        SpringAgentRunAction springAgentRunAction = new SpringAgentRunAction(
            aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory, componentRuleEnforcers,
            evaluator);

        return SpringAgentTool.of(createProperties(), springAgentRunAction::performTool);
    }

    private SpringAgentRunAction(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        super(aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory,
            componentRuleEnforcers);

        this.evaluator = evaluator;
    }

    private ActionDefinition build() {
        return new RunActionDefinitionWrapper(
            action(RUN)
                .title("Run")
                .description("Runs the agents one after the other and returns the output of the last one.")
                .properties(createProperties())
                .output()
                .resumePerform((MultipleConnectionsResumePerformFunction) this::resumePerform),
            (MultipleConnectionsPerformFunction) this::perform);
    }

    private ActionDefinition buildStream() {
        return new RunActionDefinitionWrapper(
            action(STREAM_RUN)
                .title("Run (stream)")
                .description(
                    "Runs the agents one after the other and streams the output of the last one while it is written.")
                .properties(createProperties())
                .output()
                .resumePerform((MultipleConnectionsResumePerformFunction) this::resumeStreamPerform),
            (MultipleConnectionsStreamPerformFunction) this::streamPerform);
    }

    private static List<Property> createProperties() {
        return List.of(
            string(USER_PROMPT)
                .label("Prompt")
                .description("What the agents work on. The first agent gets it as its input.")
                .controlType(ControlType.TEXT_AREA)
                .required(true),
            array(ATTACHMENTS)
                .label("Attachments")
                .description(
                    "Text files and images that belong to the prompt. Agents that share the conversation get them. " +
                        "Images need a model that supports them.")
                .items(fileEntry())
                .required(false),
            integer(MAX_AGENT_RUNS)
                .label("Maximum Agent Runs")
                .description(
                    "The run fails when its agents have run this many times in total. It stops a graph that never " +
                        "ends.")
                .minValue(1)
                .defaultValue(DEFAULT_MAX_AGENT_RUNS)
                .advancedOption(true));
    }

    private @Nullable Object perform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        return AgentStopSignal.callAgentTurn(
            () -> run(inputParameters, connectionParameters, extensions, null, RunMode.TASK, context));
    }

    /**
     * The agents of a tool can pause the run only when the agent that calls the tool can, and go on when it is resumed.
     */
    private @Nullable Object performTool(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        AgentToolPause agentToolPause = AgentToolPause.take();

        AgentToolPause.Resume agentToolResume = agentToolPause == null ? null : agentToolPause.getResume();

        Resume resume = agentToolResume == null
            ? null : fetchResume(agentToolResume.continueParameters(), agentToolResume.data(), context);

        return run(
            inputParameters, connectionParameters, extensions, resume,
            agentToolPause == null ? RunMode.TOOL : RunMode.SUSPENDABLE_TOOL, context);
    }

    private @Nullable Object resumePerform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        Parameters continueParameters, Parameters data, ActionContext context) throws Exception {

        Resume resume = fetchResume(continueParameters, data, context);

        return AgentStopSignal.callAgentTurn(
            () -> run(inputParameters, connectionParameters, extensions, resume, RunMode.TASK, context));
    }

    private SseEmitterHandler streamPerform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        return AgentStopSignal.callAgentTurn(
            () -> stream(inputParameters, connectionParameters, extensions, null, context));
    }

    private SseEmitterHandler resumeStreamPerform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        Parameters continueParameters, Parameters data, ActionContext context) throws Exception {

        Resume resume = fetchResume(continueParameters, data, context);

        return AgentStopSignal.callAgentTurn(
            () -> stream(inputParameters, connectionParameters, extensions, resume, context));
    }

    private static Resume fetchResume(Parameters continueParameters, Parameters data, ActionContext context) {
        AgentRunState agentRunState = AgentRunState.STORAGE.fetch(continueParameters, context);

        if (agentRunState == null) {
            throw new IllegalStateException(
                "The resumed Spring Agent has no stored state, so it cannot go on. Run the workflow again.");
        }

        return new Resume(agentRunState, continueParameters, data);
    }

    private @Nullable Object run(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable Resume resume, RunMode runMode, ActionContext context) throws Exception {

        List<ToolExecutionEvent> toolExecutionEvents = Collections.synchronizedList(new ArrayList<>());

        AgentRun agentRun = createRun(
            inputParameters, connectionParameters, extensions, resume,
            createToolExecutionListener(toolExecutionEvents, context), runMode, context);

        try (AutoCloseable _ = startTypingIndicators(connectionParameters, extensions, context)) {
            ModelUtils.ChatActionResult chatActionResult = ModelUtils.getChatActionResult(
                agentRun.chatClientRequestSpec()
                    .call(),
                inputParameters, false, context);

            if (agentRun.isPaused()) {
                return runMode == RunMode.TASK ? null : ToolSuspension.suspendedToolResult(context);
            }

            if (agentRun.isDeferred()) {
                return ToolSuspension.deferredToolResult();
            }

            Object response = chatActionResult.response();

            if (response instanceof String text) {
                response = agentRun.getResponse(text);
            }

            Object output = toOutput(
                new ModelUtils.ChatActionResult(response, chatActionResult.guardrailMetadata()), toolExecutionEvents,
                context);

            agentRun.finish();

            return output;
        }
    }

    private SseEmitterHandler stream(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable Resume resume, ActionContext context) {

        SseTransport sseTransport = new SseTransport();
        ThreadBoundContext threadBoundContext = ThreadBoundContext.capture();
        TurnTextSeparator turnTextSeparator = new TurnTextSeparator();

        AgentRun agentRun = createRun(
            inputParameters, connectionParameters, extensions, resume,
            AiAgentStreamChatAction.createToolExecutionListener(sseTransport, turnTextSeparator, context),
            RunMode.TASK, context);

        return AiAgentStreamChatAction.stream(
            agentRun.chatClientRequestSpec(), sseTransport, turnTextSeparator,
            text -> threadBoundContext.call(() -> {
                if (agentRun.isPaused()) {
                    return Optional.empty();
                }

                Object response = agentRun.getResponse(text);

                agentRun.finish();

                return Optional.of(response);
            })
                .orElse(null),
            () -> startTypingIndicators(connectionParameters, extensions, context), context);
    }

    private AgentRun createRun(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable Resume resume, ToolExecutionListener toolExecutionListener, RunMode runMode,
        ActionContext context) {

        Map<String, ?> extensionMap = extensions.toMap();

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensionMap);
        MemberExpressionResolver memberExpressionResolver = new MemberExpressionResolver(
            evaluator, MemberExpressions.getMemberNames(extensionMap));
        MemberOutputs memberOutputs = new MemberOutputs();
        ReplyStream replyStream = new ReplyStream();
        RunFiles runFiles = readFiles(inputParameters, context);
        ActionContextAware taskContext = (ActionContextAware) context;

        AgentRunCheckpoint agentRunCheckpoint = AgentRunCheckpoint.of(
            taskContext, List.of(inputParameters.toMap(), extensionMap), runMode != RunMode.TASK);

        AgentRunState agentRunState = fetchState(resume, agentRunCheckpoint);

        AgentRunJournal agentRunJournal = new AgentRunJournal(agentRunState, agentRunCheckpoint);

        ChatClientMemberAgentFactory memberAgentFactory = new ChatClientMemberAgentFactory(
            clusterElementMap, connectionParameters, toolExecutionListener, agentRunJournal, replyStream, resume,
            inputParameters.get(TOOL_SIMULATIONS), taskContext);

        AgentGraphChatModel agentGraphChatModel = new AgentGraphChatModel(
            agentRunJournal,
            () -> {
                memberOutputs.clear();

                AgentGraphFactory agentGraphFactory = new AgentGraphFactory(
                    memberAgentFactory, memberExpressionResolver, memberOutputs, agentRunJournal,
                    new MemberRunObserver(context), runFiles,
                    inputParameters.getInteger(MAX_AGENT_RUNS, DEFAULT_MAX_AGENT_RUNS));

                return agentGraphFactory.createGraph(clusterElementMap.getClusterElements(AGENTS),
                    runMode != RunMode.TOOL);
            },
            () -> {
                if (memberAgentFactory.isDeferred()) {
                    agentRunJournal.saveDeferredRuns();

                    return true;
                }

                return suspendIfPaused(memberAgentFactory.getPausedRun(), agentRunJournal, runMode, taskContext);
            },
            replyStream);

        List<Message> messages = agentRunState == null
            ? List.of(createPrompt(inputParameters.getRequiredString(USER_PROMPT) + runFiles.text(), runFiles))
            : withMedia(agentRunState.conversation(), runFiles);

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = createContainerRequestSpec(
            agentGraphChatModel, inputParameters, connectionParameters, clusterElementMap, messages,
            agentRunState != null, context);

        return new AgentRun(agentRunCheckpoint, chatClientRequestSpec, memberAgentFactory, memberOutputs);
    }

    private static UserMessage createPrompt(String text, RunFiles runFiles) {
        return UserMessage.builder()
            .text(text)
            .media(runFiles.media())
            .build();
    }

    private static RunFiles readFiles(Parameters inputParameters, ActionContext context) {
        List<FileEntry> attachments = inputParameters.getList(ATTACHMENTS, FileEntry.class);

        if (attachments == null || attachments.isEmpty()) {
            return RunFiles.EMPTY;
        }

        UserMessage userMessage = ModelUtils.createUserMessage("", attachments, context);

        return new RunFiles(userMessage.getText(), userMessage.getMedia());
    }

    private static List<Message> withMedia(ConversationState conversation, RunFiles runFiles) {
        List<Message> messages = new ArrayList<>(conversation.toMessages());

        if (!runFiles.media()
            .isEmpty() && messages.getLast() instanceof UserMessage userMessage) {

            messages.set(messages.size() - 1, createPrompt(userMessage.getText(), runFiles));
        }

        return messages;
    }

    /**
     * What the run goes on from: the pause it is resumed after, or what an earlier try has finished before it failed.
     */
    private static @Nullable AgentRunState fetchState(
        @Nullable Resume resume, @Nullable AgentRunCheckpoint agentRunCheckpoint) {

        AgentRunState checkpointState = agentRunCheckpoint == null ? null : agentRunCheckpoint.fetchState();

        return resume == null ? checkpointState : resume.agentRunState();
    }

    /**
     * Pauses the task for the answer an agent waits for, and keeps what the other agents have finished. Returns
     * {@code false} when no agent waits.
     */
    private static boolean suspendIfPaused(
        @Nullable PausedRun pausedRun, AgentRunJournal agentRunJournal, RunMode runMode,
        ActionContextAware taskContext) {

        if (pausedRun == null) {
            return false;
        }

        ActionContext.Suspend suspend = pausedRun.suspend();

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        AgentRunState.STORAGE.put(continueParameters, agentRunJournal.toState(pausedRun.runId()), taskContext);

        if (runMode != RunMode.TASK) {
            continueParameters = NestedAgentSuspension.nest(continueParameters);

            AgentRunState.STORAGE.remove(continueParameters);
        }

        taskContext.suspend(new ActionContext.Suspend(continueParameters, suspend.expiresAt()));

        return true;
    }

    private static void checkTools(ClusterElement member, ClusterElementMap clusterElementMap) {
        for (ClusterElement tool : clusterElementMap.getClusterElements(TOOLS)) {
            String toolName = tool.getClusterElementName();

            if (APPROVAL_TOOL_GATE.equals(toolName) ||
                ASK_USER_QUESTION_TOOL.equals(toolName) ||
                (APPROVAL.equals(tool.getComponentName()) && REQUEST_APPROVAL.equals(toolName))) {

                throw new IllegalStateException(
                    ("'%s' cannot be attached to agent '%s': an agent cannot wait for an approval or an answer when " +
                        "it is part of a parallel group that uses the first result, or of a tool that is not called by an "
                        +
                        "agent of a workflow.").formatted(
                            tool.getWorkflowNodeName(), member.getWorkflowNodeName()));
            }
        }
    }

    private static ToolSuspensionException createNotSuspendableException(ClusterElement member) {
        String message =
            ("Agent '%s' is part of a parallel group that uses the first result, or of a tool that is not called " +
                "by an agent of a workflow, so its tools cannot pause the run.").formatted(
                    member.getWorkflowNodeName());

        return new ToolSuspensionException(message, new IllegalStateException(message));
    }

    private static class RunActionDefinitionWrapper extends AbstractActionDefinitionWrapper {

        private final BasePerformFunction performFunction;

        private RunActionDefinitionWrapper(ActionDefinition actionDefinition, BasePerformFunction performFunction) {
            super(actionDefinition);

            this.performFunction = performFunction;
        }

        @Override
        public Optional<? extends BasePerformFunction> getPerform() {
            return Optional.of(performFunction);
        }
    }

    private enum RunMode {

        /**
         * The agents are the task, so they pause and resume it.
         */
        TASK,

        /**
         * Another agent called the agents as a tool, and is paused and resumed together with them.
         */
        SUSPENDABLE_TOOL,

        /**
         * The caller cannot be resumed, so the agents must not pause.
         */
        TOOL
    }

    /**
     * One run of the container that is ready to start.
     */
    private record AgentRun(
        @Nullable AgentRunCheckpoint agentRunCheckpoint, ChatClient.ChatClientRequestSpec chatClientRequestSpec,
        ChatClientMemberAgentFactory memberAgentFactory, MemberOutputs memberOutputs) {

        private void finish() {
            if (agentRunCheckpoint != null) {
                agentRunCheckpoint.removeAfterSuccess();
            }
        }

        private Object getResponse(String text) {
            return memberOutputs.getValue(text);
        }

        /**
         * Whether the run has to be called again, because another agent of the task pauses first.
         */
        private boolean isDeferred() {
            return memberAgentFactory.isDeferred();
        }

        private boolean isPaused() {
            return !isDeferred() && memberAgentFactory.getPausedRun() != null;
        }
    }

    /**
     * What a paused run goes on with.
     */
    private record Resume(AgentRunState agentRunState, Parameters continueParameters, Parameters data) {
    }

    /**
     * The run of the agent that paused the task.
     */
    private record PausedRun(String runId, ActionContext.Suspend suspend) {
    }

    private class ChatClientMemberAgentFactory implements MemberAgentFactory {

        private final AgentRunJournal agentRunJournal;
        private final Map<String, ComponentConnection> connectionParameters;
        private final ClusterElementMap containerClusterElementMap;
        private volatile boolean deferred;
        private final AtomicReference<@Nullable PausedRun> pausedRunReference = new AtomicReference<>();
        private final ReplyStream replyStream;
        private final AtomicReference<@Nullable Resume> resumeReference;
        private final ActionContextAware taskContext;
        private final ToolExecutionListener toolExecutionListener;
        private final @Nullable Object toolSimulations;

        private ChatClientMemberAgentFactory(
            ClusterElementMap containerClusterElementMap, Map<String, ComponentConnection> connectionParameters,
            ToolExecutionListener toolExecutionListener, AgentRunJournal agentRunJournal, ReplyStream replyStream,
            @Nullable Resume resume, @Nullable Object toolSimulations, ActionContextAware taskContext) {

            this.agentRunJournal = agentRunJournal;
            this.connectionParameters = connectionParameters;
            this.containerClusterElementMap = containerClusterElementMap;
            this.replyStream = replyStream;
            this.resumeReference = new AtomicReference<>(resume);
            this.taskContext = taskContext;
            this.toolExecutionListener = toolExecutionListener;
            this.toolSimulations = toolSimulations;
        }

        @Override
        public MemberAgent createAgent(
            ClusterElement member, Parameters memberParameters, Map<String, ?> extensions, String runId,
            MemberPosition memberPosition, List<Media> media) {

            boolean suspendable = memberPosition.suspendable();
            Parameters parameters = withToolSimulations(memberParameters);
            ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

            if (!suspendable) {
                checkTools(member, clusterElementMap);
            }

            ActionContextAware memberContext = taskContext.createMemberContext(() -> {
                if (!suspendable) {
                    throw createNotSuspendableException(member);
                }

                return reserveSuspend(runId);
            });

            ResumedTurn resumedTurn = resolveResumedTurn(parameters, extensions, runId, memberContext);

            Agent<String, String> agent = null;

            // an approved tool can pause the run again before the agent goes on
            if (memberContext.getSuspend() == null) {
                ChatClient chatClient = createMemberChatClient(
                    parameters, connectionParameters, withDefaultModel(member, clusterElementMap),
                    toolExecutionListener,
                    chatModel -> decorateChatModel(chatModel, parameters, clusterElementMap, memberPosition, media),
                    memberContext, suspendable, resumedTurn);

                agent = ChatClientAgent.builder(chatClient)
                    .name(member.getWorkflowNodeName())
                    .build();
            }

            ChatClientMemberAgent memberAgent = new ChatClientMemberAgent(
                agent, member, memberContext, parameters, resumedTurn, runId, suspendable, this);

            memberAgent.isPaused();

            return memberAgent;
        }

        @Override
        public GuardrailResult checkText(ClusterElement member, Map<String, ?> extensions, String text) {
            ClusterElementMap clusterElementMap = ClusterElementMap.of(GuardrailSides.withInputOnly(extensions));

            if (clusterElementMap.getClusterElements(GUARDRAILS)
                .isEmpty()) {

                throw new IllegalStateException(
                    "'%s' has no guardrails. Add one to it or remove it.".formatted(member.getWorkflowNodeName()));
            }

            ModelUtils.ChatActionResult chatActionResult = applyGuardrails(
                text, connectionParameters, clusterElementMap, taskContext);

            return new GuardrailResult(
                String.valueOf(chatActionResult.response()), chatActionResult.guardrailMetadata());
        }

        @Override
        public UserMessage createPrompt(Parameters parameters, String prompt) {
            List<FileEntry> attachments = parameters.getList(ATTACHMENTS, FileEntry.class);

            return attachments == null || attachments.isEmpty()
                ? new UserMessage(prompt) : ModelUtils.createUserMessage(prompt, attachments, taskContext);
        }

        /**
         * An answer that is checked or converted after the model has given it is not streamed.
         */
        private ChatModel decorateChatModel(
            ChatModel chatModel, Parameters parameters, ClusterElementMap clusterElementMap,
            MemberPosition memberPosition, List<Media> media) {

            ChatModel decoratedChatModel = media.isEmpty() ? chatModel : new MediaAttachingChatModel(chatModel, media);

            boolean streamed = memberPosition.last() && replyStream.isOpen() &&
                !isResponseFormatRequired(parameters) && clusterElementMap.getClusterElements(GUARDRAILS)
                    .isEmpty();

            return streamed ? new ReplyStreamingChatModel(decoratedChatModel, replyStream) : decoratedChatModel;
        }

        private @Nullable PausedRun getPausedRun() {
            return pausedRunReference.get();
        }

        /**
         * Notes that the agent has to go on later: after the answer it asked for, or after the agent that paused first.
         */
        private void pause(String runId, ActionContext.Suspend suspend) {
            Map<String, ?> continueParameters = suspend.continueParameters();

            if (continueParameters.get(
                SuspendableToolCallingManager.DEFERRED_CONVERSATION_CONTINUE_PARAMETER_KEY) instanceof ConversationState conversationState) {

                agentRunJournal.deferRun(runId, conversationState);
            } else {
                pausedRunReference.set(new PausedRun(runId, suspend));
            }
        }

        private boolean isDeferred() {
            return deferred;
        }

        /**
         * Agents that are a tool of another agent wait for their own group first, and then for the agents that run at
         * the same time as the one that called them.
         */
        private boolean reserveSuspend(String runId) {
            if (!agentRunJournal.reserveSuspend(runId)) {
                return false;
            }

            if (ToolSuspension.mustDefer(taskContext)) {
                deferred = true;

                return false;
            }

            return true;
        }

        private @Nullable ResumedTurn resolveResumedTurn(
            Parameters parameters, Map<String, ?> extensions, String runId, ActionContextAware memberContext) {

            Resume resume = resumeReference.get();

            if (resume != null) {
                AgentRunState agentRunState = resume.agentRunState();

                // the answer is used once, because an approved tool must not run again
                if (runId.equals(agentRunState.pausedRun()) && resumeReference.compareAndSet(resume, null)) {
                    try {
                        return SpringAgentRunAction.this.resolveResumedTurn(
                            parameters, connectionParameters, extensions, resume.continueParameters(), resume.data(),
                            toolExecutionListener, memberContext);
                    } catch (RuntimeException exception) {
                        throw exception;
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception.getMessage(), exception);
                    }
                }
            }

            ConversationState deferredConversation = agentRunJournal.fetchDeferredConversation(runId);

            return deferredConversation == null
                ? null : ResumedTurn.withDeferredToolCalls(deferredConversation.toMessages());
        }

        /**
         * An evaluation simulates tools for the whole container, whichever agent they belong to.
         */
        private Parameters withToolSimulations(Parameters memberParameters) {
            if (toolSimulations == null) {
                return memberParameters;
            }

            Map<String, Object> parameterMap = new HashMap<>(memberParameters.toMap());

            parameterMap.put(TOOL_SIMULATIONS, toolSimulations);

            return ParametersFactory.create(parameterMap);
        }

        /**
         * An agent without a model of its own uses the model of the container.
         */
        private ClusterElementMap withDefaultModel(ClusterElement member, ClusterElementMap clusterElementMap) {
            if (clusterElementMap.fetchClusterElement(MODEL)
                .isPresent()) {

                return clusterElementMap;
            }

            ClusterElement model = containerClusterElementMap.fetchClusterElement(MODEL)
                .orElseThrow(() -> new IllegalStateException(
                    "Agent '%s' has no model. Select a model for the agent or for the Spring Agent.".formatted(
                        member.getWorkflowNodeName())));

            return clusterElementMap.with(MODEL, model);
        }
    }

    private record ChatClientMemberAgent(
        @Nullable Agent<String, String> agent, ClusterElement member, ActionContextAware memberContext,
        Parameters parameters, @Nullable ResumedTurn resumedTurn, String runId, boolean suspendable,
        ChatClientMemberAgentFactory memberAgentFactory) implements MemberAgent {

        @Override
        public @Nullable Agent<String, String> getAgent() {
            return agent;
        }

        @Override
        public List<Message> getResumedToolRounds() {
            return resumedTurn == null ? List.of() : resumedTurn.getToolRounds();
        }

        @Override
        public boolean isPaused() {
            ActionContext.Suspend suspend = memberContext.getSuspend();

            if (suspend == null) {
                return false;
            }

            if (!suspendable) {
                throw createNotSuspendableException(member);
            }

            memberAgentFactory.pause(runId, suspend);

            return true;
        }

        @Override
        public Object toValue(String reply) {
            return Objects.requireNonNull(
                ModelUtils.toChatResponse(reply, parameters, isResponseFormatRequired(parameters), memberContext));
        }
    }
}
