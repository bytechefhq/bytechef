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
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER_PROMPT;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.RUN;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.component.ai.agent.action.AbstractAiAgentChatAction;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphChatModel;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphFactory;
import com.bytechef.component.ai.agent.spring.graph.AgentRunCheckpoint;
import com.bytechef.component.ai.agent.spring.graph.AgentRunJournal;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState;
import com.bytechef.component.ai.agent.spring.graph.MemberAgent;
import com.bytechef.component.ai.agent.spring.graph.MemberAgentFactory;
import com.bytechef.component.ai.agent.spring.graph.MemberExpressionResolver;
import com.bytechef.component.ai.agent.spring.graph.MemberOutputs;
import com.bytechef.component.ai.agent.spring.graph.MemberRunObserver;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.ResumedTurn;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.AbstractActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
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
import org.springframework.ai.model.tool.ToolCallingManager;

/**
 * Runs the agents of the container as one task.
 *
 * @author Ivica Cardic
 */
public class SpringAgentRunAction extends AbstractAiAgentChatAction {

    private static final String APPROVAL = "approval";
    private static final String APPROVAL_TOOL_GATE = "approvalToolGate";
    private static final String REQUEST_APPROVAL = "requestApproval";

    private final Evaluator evaluator;

    public static ActionDefinition of(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        ToolCallingManager toolCallingManager, List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        SpringAgentRunAction springAgentRunAction = new SpringAgentRunAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, componentRuleEnforcers, evaluator);

        return springAgentRunAction.build();
    }

    private SpringAgentRunAction(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        ToolCallingManager toolCallingManager, List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        super(aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, componentRuleEnforcers);

        this.evaluator = evaluator;
    }

    private ActionDefinition build() {
        return new RunActionDefinitionWrapper(
            action(RUN)
                .title("Run")
                .description("Runs the agents one after the other and returns the output of the last one.")
                .properties(
                    string(USER_PROMPT)
                        .label("Prompt")
                        .description("What the agents work on. The first agent gets it as its input.")
                        .controlType(ControlType.TEXT_AREA)
                        .required(true),
                    integer(MAX_AGENT_RUNS)
                        .label("Maximum Agent Runs")
                        .description(
                            "The run fails when its agents have run this many times in total. It stops a graph that " +
                                "never ends.")
                        .minValue(1)
                        .defaultValue(DEFAULT_MAX_AGENT_RUNS)
                        .advancedOption(true))
                .output()
                .resumePerform((MultipleConnectionsResumePerformFunction) this::resumePerform));
    }

    private @Nullable Object perform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        return AgentStopSignal.callAgentTurn(
            () -> run(inputParameters, connectionParameters, extensions, null, context));
    }

    private @Nullable Object resumePerform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        Parameters continueParameters, Parameters data, ActionContext context) throws Exception {

        AgentRunState agentRunState = AgentRunState.STORAGE.fetch(continueParameters, context);

        if (agentRunState == null) {
            throw new IllegalStateException(
                "The resumed Spring Agent has no stored state, so it cannot go on. Run the workflow again.");
        }

        return AgentStopSignal.callAgentTurn(
            () -> run(
                inputParameters, connectionParameters, extensions, new Resume(agentRunState, continueParameters, data),
                context));
    }

    private @Nullable Object run(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable Resume resume, ActionContext context) throws Exception {

        List<ToolExecutionEvent> toolExecutionEvents = Collections.synchronizedList(new ArrayList<>());
        Map<String, ?> extensionMap = extensions.toMap();

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensionMap);
        MemberExpressionResolver memberExpressionResolver = new MemberExpressionResolver(
            evaluator, MemberExpressions.getMemberNames(extensionMap));
        MemberOutputs memberOutputs = new MemberOutputs();
        ActionContextAware taskContext = (ActionContextAware) context;

        AgentRunCheckpoint agentRunCheckpoint = AgentRunCheckpoint.of(
            taskContext, List.of(inputParameters.toMap(), extensionMap));

        AgentRunState agentRunState = fetchState(resume, agentRunCheckpoint);

        AgentRunJournal agentRunJournal = new AgentRunJournal(agentRunState, agentRunCheckpoint);

        ChatClientMemberAgentFactory memberAgentFactory = new ChatClientMemberAgentFactory(
            clusterElementMap, connectionParameters, createToolExecutionListener(toolExecutionEvents, context),
            agentRunJournal, resume, inputParameters.get(TOOL_SIMULATIONS), taskContext);

        try (AutoCloseable _ = startTypingIndicators(connectionParameters, extensions, context)) {
            AgentGraphChatModel agentGraphChatModel = new AgentGraphChatModel(
                agentRunJournal,
                () -> {
                    memberOutputs.clear();

                    AgentGraphFactory agentGraphFactory = new AgentGraphFactory(
                        memberAgentFactory, memberExpressionResolver, memberOutputs, agentRunJournal,
                        new MemberRunObserver(context),
                        inputParameters.getInteger(MAX_AGENT_RUNS, DEFAULT_MAX_AGENT_RUNS));

                    return agentGraphFactory.createGraph(clusterElementMap.getClusterElements(AGENTS));
                },
                () -> memberAgentFactory.getPausedRun() != null);

            List<Message> messages = agentRunState == null
                ? List.of(new UserMessage(inputParameters.getRequiredString(USER_PROMPT)))
                : agentRunState.conversation()
                    .toMessages();

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = createContainerRequestSpec(
                agentGraphChatModel, inputParameters, connectionParameters, clusterElementMap, messages,
                agentRunState != null, context);

            ModelUtils.ChatActionResult chatActionResult = ModelUtils.getChatActionResult(
                chatClientRequestSpec.call(), inputParameters, false, context);

            PausedRun pausedRun = memberAgentFactory.getPausedRun();

            if (pausedRun != null) {
                suspend(pausedRun, agentRunJournal, taskContext);

                return null;
            }

            Object response = chatActionResult.response();

            if (response instanceof String text) {
                response = memberOutputs.getValue(text);
            }

            Object output = toOutput(
                new ModelUtils.ChatActionResult(response, chatActionResult.guardrailMetadata()), toolExecutionEvents,
                context);

            if (agentRunCheckpoint != null) {
                agentRunCheckpoint.remove();
            }

            return output;
        }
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
     * Pauses the task for the answer the agent waits for, and keeps what the other agents have finished.
     */
    private static void suspend(
        PausedRun pausedRun, AgentRunJournal agentRunJournal, ActionContextAware taskContext) {

        ActionContext.Suspend suspend = pausedRun.suspend();

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        AgentRunState.STORAGE.put(continueParameters, agentRunJournal.toState(pausedRun.runId()), taskContext);

        taskContext.suspend(new ActionContext.Suspend(continueParameters, suspend.expiresAt()));
    }

    private static void checkTools(ClusterElement member, ClusterElementMap clusterElementMap) {
        for (ClusterElement tool : clusterElementMap.getClusterElements(TOOLS)) {
            String toolName = tool.getClusterElementName();

            if (APPROVAL_TOOL_GATE.equals(toolName) ||
                (APPROVAL.equals(tool.getComponentName()) && REQUEST_APPROVAL.equals(toolName))) {

                throw new IllegalStateException(
                    ("'%s' cannot be attached to agent '%s': the agent is in a parallel group that uses the first " +
                        "result, so it cannot wait for an approval. Let the group wait for all results.").formatted(
                            tool.getWorkflowNodeName(), member.getWorkflowNodeName()));
            }
        }
    }

    private static ToolSuspensionException createNotSuspendableException(ClusterElement member) {
        String message =
            ("Agent '%s' is in a parallel group that uses the first result, so its tools cannot pause the " +
                "run.").formatted(member.getWorkflowNodeName());

        return new ToolSuspensionException(message, new IllegalStateException(message));
    }

    private class RunActionDefinitionWrapper extends AbstractActionDefinitionWrapper {

        private RunActionDefinitionWrapper(ActionDefinition actionDefinition) {
            super(actionDefinition);
        }

        @Override
        public Optional<? extends BasePerformFunction> getPerform() {
            return Optional.of((MultipleConnectionsPerformFunction) SpringAgentRunAction.this::perform);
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
        private final AtomicReference<@Nullable PausedRun> pausedRunReference = new AtomicReference<>();
        private final AtomicReference<@Nullable Resume> resumeReference;
        private final ActionContextAware taskContext;
        private final ToolExecutionListener toolExecutionListener;
        private final @Nullable Object toolSimulations;

        private ChatClientMemberAgentFactory(
            ClusterElementMap containerClusterElementMap, Map<String, ComponentConnection> connectionParameters,
            ToolExecutionListener toolExecutionListener, AgentRunJournal agentRunJournal, @Nullable Resume resume,
            @Nullable Object toolSimulations, ActionContextAware taskContext) {

            this.agentRunJournal = agentRunJournal;
            this.connectionParameters = connectionParameters;
            this.containerClusterElementMap = containerClusterElementMap;
            this.resumeReference = new AtomicReference<>(resume);
            this.taskContext = taskContext;
            this.toolExecutionListener = toolExecutionListener;
            this.toolSimulations = toolSimulations;
        }

        @Override
        public MemberAgent createAgent(
            ClusterElement member, Parameters memberParameters, Map<String, ?> extensions, String runId,
            boolean suspendable) {

            Parameters parameters = withToolSimulations(memberParameters);
            ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

            if (!suspendable) {
                checkTools(member, clusterElementMap);
            }

            ActionContextAware memberContext = taskContext.createMemberContext(() -> {
                if (!suspendable) {
                    throw createNotSuspendableException(member);
                }

                return agentRunJournal.reserveSuspend(runId);
            });

            ResumedTurn resumedTurn = resolveResumedTurn(parameters, extensions, runId, memberContext);

            Agent<String, String> agent = null;

            // an approved tool can pause the run again before the agent goes on
            if (memberContext.getSuspend() == null) {
                ChatClient chatClient = createMemberChatClient(
                    parameters, connectionParameters, withDefaultModel(member, clusterElementMap),
                    toolExecutionListener, memberContext, suspendable, resumedTurn);

                agent = ChatClientAgent.builder(chatClient)
                    .name(member.getWorkflowNodeName())
                    .build();
            }

            ChatClientMemberAgent memberAgent = new ChatClientMemberAgent(
                agent, member, memberContext, parameters, resumedTurn, runId, suspendable, this);

            memberAgent.isPaused();

            return memberAgent;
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
