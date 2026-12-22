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
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.RUN;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.component.ai.agent.action.AbstractAiAgentChatAction;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphChatModel;
import com.bytechef.component.ai.agent.spring.graph.AgentGraphFactory;
import com.bytechef.component.ai.agent.spring.graph.MemberAgentFactory;
import com.bytechef.component.ai.agent.spring.graph.MemberExpressionResolver;
import com.bytechef.component.ai.agent.spring.graph.MemberOutputs;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.AbstractActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.chat.client.ChatClient;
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
                .output());
    }

    private @Nullable Object perform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        return AgentStopSignal.callAgentTurn(
            () -> doPerform(inputParameters, connectionParameters, extensions, context));
    }

    private @Nullable Object doPerform(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context) throws Exception {

        List<ToolExecutionEvent> toolExecutionEvents = Collections.synchronizedList(new ArrayList<>());
        Map<String, ?> extensionMap = extensions.toMap();

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensionMap);
        MemberExpressionResolver memberExpressionResolver = new MemberExpressionResolver(
            evaluator, MemberExpressions.getMemberNames(extensionMap));
        MemberOutputs memberOutputs = new MemberOutputs();

        MemberAgentFactory memberAgentFactory = new ChatClientMemberAgentFactory(
            clusterElementMap, connectionParameters, createToolExecutionListener(toolExecutionEvents, context),
            context);

        try (AutoCloseable _ = startTypingIndicators(connectionParameters, extensions, context)) {
            AgentGraphChatModel agentGraphChatModel = new AgentGraphChatModel(() -> {
                AgentGraphFactory agentGraphFactory = new AgentGraphFactory(
                    memberAgentFactory, memberExpressionResolver, memberOutputs,
                    inputParameters.getInteger(MAX_AGENT_RUNS, DEFAULT_MAX_AGENT_RUNS));

                return agentGraphFactory.createGraph(clusterElementMap.getClusterElements(AGENTS));
            });

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = createContainerRequestSpec(
                agentGraphChatModel, inputParameters, connectionParameters, clusterElementMap,
                List.of(new UserMessage(inputParameters.getRequiredString(USER_PROMPT))), context);

            ModelUtils.ChatActionResult chatActionResult = ModelUtils.getChatActionResult(
                chatClientRequestSpec.call(), inputParameters, false, context);

            Object response = chatActionResult.response();

            if (response instanceof String text) {
                response = memberOutputs.getValue(text);
            }

            return toOutput(
                new ModelUtils.ChatActionResult(response, chatActionResult.guardrailMetadata()), toolExecutionEvents,
                context);
        }
    }

    private static void checkNotSuspended(ClusterElement member, ActionContext context) {
        if (context instanceof ActionContextAware actionContextAware && actionContextAware.getSuspend() != null) {
            throw new IllegalStateException(
                "A tool of agent '%s' asked to pause the run, which a Spring Agent does not support yet".formatted(
                    member.getWorkflowNodeName()));
        }
    }

    private static void checkTools(ClusterElement member, ClusterElementMap clusterElementMap) {
        for (ClusterElement tool : clusterElementMap.getClusterElements(TOOLS)) {
            String toolName = tool.getClusterElementName();

            if (APPROVAL_TOOL_GATE.equals(toolName) ||
                (APPROVAL.equals(tool.getComponentName()) && REQUEST_APPROVAL.equals(toolName))) {

                throw new IllegalStateException(
                    ("'%s' cannot be attached to agent '%s': a Spring Agent cannot pause for an approval yet. Use an " +
                        "AI Agent for a tool that needs an approval.").formatted(
                            tool.getWorkflowNodeName(), member.getWorkflowNodeName()));
            }
        }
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

    private class ChatClientMemberAgentFactory implements MemberAgentFactory {

        private final Map<String, ComponentConnection> connectionParameters;
        private final ClusterElementMap containerClusterElementMap;
        private final ActionContext context;
        private final ToolExecutionListener toolExecutionListener;

        private ChatClientMemberAgentFactory(
            ClusterElementMap containerClusterElementMap, Map<String, ComponentConnection> connectionParameters,
            ToolExecutionListener toolExecutionListener, ActionContext context) {

            this.connectionParameters = connectionParameters;
            this.containerClusterElementMap = containerClusterElementMap;
            this.context = context;
            this.toolExecutionListener = toolExecutionListener;
        }

        @Override
        public Agent<String, String> createAgent(
            ClusterElement member, Parameters parameters, ClusterElementMap clusterElementMap) {

            checkTools(member, clusterElementMap);

            ChatClient chatClient = createMemberChatClient(
                parameters, connectionParameters, withDefaultModel(member, clusterElementMap), toolExecutionListener,
                context);

            return ChatClientAgent.builder(chatClient)
                .name(member.getWorkflowNodeName())
                .build();
        }

        @Override
        public Object toValue(ClusterElement member, Parameters parameters, String reply) {
            checkNotSuspended(member, context);

            return Objects.requireNonNull(
                ModelUtils.toChatResponse(reply, parameters, isResponseFormatRequired(parameters), context));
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
}
