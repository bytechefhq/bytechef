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

package com.bytechef.component.ai.agent.utils.cluster;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.component.definition.ai.agent.SubagentFunction.SUBAGENT;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.component.ai.agent.utils.cluster.subagent.ClusterElementCallObservingSubagentExecutor;
import com.bytechef.component.ai.agent.utils.cluster.subagent.ClusterElementSubagentExecutor;
import com.bytechef.component.ai.agent.utils.cluster.subagent.ClusterElementSubagentResolver;
import com.bytechef.component.ai.agent.utils.cluster.subagent.TenantAwareTaskRepository;
import com.bytechef.component.ai.agent.utils.cluster.subagent.ToolCallLoggingSubagentExecutor;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementCallObservingToolCallback;
import com.bytechef.component.ai.llm.tool.ClusterElementConnections;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.ai.llm.tool.ToolCallLoggingToolCallback;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.guardrails.AgentGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallTarget;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementFailureAttributingChatModel;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;
import org.springaicommunity.agent.common.task.subagent.SubagentExecutor;
import org.springaicommunity.agent.common.task.subagent.SubagentType;
import org.springaicommunity.agent.tools.task.TaskOutputTool;
import org.springaicommunity.agent.tools.task.TaskTool;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * Provides a task tool that delegates complex tasks to specialized sub-agents.
 *
 * @author Ivica Cardic
 */
public class AiAgentUtilsTaskTool {

    private static final String TASK_TOOL = "taskTool";

    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ClusterElementToolCallbacks clusterElementToolCallbacks;
    private final List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders;

    public final ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> clusterElementDefinition;

    @SuppressFBWarnings("EI")
    public AiAgentUtilsTaskTool(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.clusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers);
        this.workspaceGuardrailsProviders = workspaceGuardrailsProviders;

        this.clusterElementDefinition =
            ComponentDsl.<MultipleConnectionsToolCallbackProviderFunction>clusterElement(TASK_TOOL)
                .title("Task Tool")
                .description("Delegate tasks to subagents you define, each limited to the tools you attach to it.")
                .type(TOOLS)
                .object(() -> this::apply);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private ToolCallbackProvider apply(
        Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
        Map<String, ComponentConnection> componentConnections, Context context) throws Exception {

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        List<ClusterElement> subagentClusterElements = clusterElementMap.getClusterElements(SUBAGENT);

        checkSubagentTools(subagentClusterElements);

        AgentGuardrails agentGuardrails = AgentGuardrails.of(workspaceGuardrailsProviders, context);

        ChatModel defaultChatModel = resolveChatModel(
            clusterElementMap, componentConnections, agentGuardrails, context);

        ClusterElementSubagentResolver subagentResolver = new ClusterElementSubagentResolver(subagentClusterElements);

        ClusterElementSubagentExecutor subagentExecutor = new ClusterElementSubagentExecutor(
            defaultChatModel,
            subagentClusterElement -> resolveChatModel(
                ClusterElementMap.of(subagentClusterElement.getExtensions()), componentConnections, agentGuardrails,
                context),
            subagentClusterElement -> buildSubagentToolCallbacks(
                subagentClusterElement,
                ClusterElementConnections.of(clusterElementMap, subagentClusterElement, componentConnections),
                agentGuardrails, context)
                    .stream()
                    .map(agentGuardrails::propagateFailures)
                    .toList());

        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        ToolCallback taskToolCallback = TaskTool.builder()
            .subagentTypes(new SubagentType(subagentResolver, observe(subagentExecutor, context)))
            .subagentReferences(subagentResolver.getReferences())
            .taskRepository(taskRepository)
            .build();

        ToolCallback taskOutputToolCallback = TaskOutputTool.builder()
            .taskRepository(taskRepository)
            .build();

        return ToolCallbackProvider.from(
            agentGuardrails.propagateFailures(taskToolCallback),
            agentGuardrails.propagateFailures(taskOutputToolCallback));
    }

    static void checkSubagentTools(List<ClusterElement> subagentClusterElements) {
        for (ClusterElement subagentClusterElement : subagentClusterElements) {
            ClusterElementMap subagentClusterElementMap = ClusterElementMap.of(subagentClusterElement.getExtensions());

            for (ClusterElement toolClusterElement : subagentClusterElementMap.getClusterElements(TOOLS)) {
                checkSubagentTool(subagentClusterElement, toolClusterElement);

                if (TASK_TOOL.equals(toolClusterElement.getClusterElementName())) {
                    ClusterElementMap taskToolClusterElementMap = ClusterElementMap.of(
                        toolClusterElement.getExtensions());

                    checkSubagentTools(taskToolClusterElementMap.getClusterElements(SUBAGENT));
                }
            }
        }
    }

    private static void checkSubagentTool(ClusterElement subagentClusterElement, ClusterElement toolClusterElement) {
        String clusterElementName = toolClusterElement.getClusterElementName();

        if (AiAgentUtilsApprovalToolGate.APPROVAL_TOOL_GATE.equals(clusterElementName)) {
            throw new IllegalStateException(
                ("Approval gate '%s' cannot be attached to subagent '%s' — a subagent cannot pause for an approval. " +
                    "Attach the gate directly to the agent instead.")
                        .formatted(
                            toolClusterElement.getWorkflowNodeName(), subagentClusterElement.getWorkflowNodeName()));
        }

        if (AiAgentUtilsApprovalToolGate.APPROVAL.equals(toolClusterElement.getComponentName()) &&
            AiAgentUtilsApprovalToolGate.REQUEST_APPROVAL.equals(clusterElementName)) {

            throw new IllegalStateException(
                ("'requestApproval' tool '%s' cannot be attached to subagent '%s' — a subagent cannot pause for an " +
                    "approval. Attach it directly to the agent instead.")
                        .formatted(
                            toolClusterElement.getWorkflowNodeName(), subagentClusterElement.getWorkflowNodeName()));
        }
    }

    List<ToolCallback> buildSubagentToolCallbacks(
        ClusterElement subagentClusterElement, Map<String, ComponentConnection> componentConnections,
        AgentGuardrails agentGuardrails, Context context) {

        ClusterElementMap subagentClusterElementMap = ClusterElementMap.of(subagentClusterElement.getExtensions());

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ClusterElement toolClusterElement : subagentClusterElementMap.getClusterElements(TOOLS)) {
            List<ToolCallback> checkedToolCallbacks = clusterElementToolCallbacks.buildNonSuspending(
                toolClusterElement,
                ClusterElementConnections.of(subagentClusterElementMap, toolClusterElement, componentConnections),
                (ActionContext) context)
                .stream()
                .map(agentGuardrails::checkToolInput)
                .toList();

            toolCallbacks.addAll(
                ClusterElementCallObservingToolCallback.wrap(
                    ToolCallLoggingToolCallback.wrap(checkedToolCallbacks, context),
                    toolClusterElement.getWorkflowNodeName(), toolClusterElement.getComponentName(), context));
        }

        return toolCallbacks;
    }

    private static SubagentExecutor observe(SubagentExecutor subagentExecutor, Context context) {
        if (!(context instanceof ActionContextAware actionContextAware)) {
            return subagentExecutor;
        }

        Long jobId = actionContextAware.getJobId();
        Long taskExecutionId = actionContextAware.getTaskExecutionId();

        if (jobId == null || taskExecutionId == null) {
            return subagentExecutor;
        }

        return new ClusterElementCallObservingSubagentExecutor(
            new ToolCallLoggingSubagentExecutor(subagentExecutor, context), jobId, taskExecutionId,
            ClusterElementCallRecorder.getInstance());
    }

    @Nullable
    private ChatModel resolveChatModel(
        ClusterElementMap clusterElementMap, Map<String, ComponentConnection> componentConnections,
        AgentGuardrails agentGuardrails, Context context) {

        Optional<ClusterElement> modelElement = clusterElementMap.fetchClusterElement(MODEL);

        if (modelElement.isEmpty()) {
            return null;
        }

        ClusterElement element = modelElement.get();

        ModelFunction modelFunction = clusterElementDefinitionService.getClusterElement(
            element.getComponentName(), element.getComponentVersion(), element.getClusterElementName());

        ComponentConnection connection = componentConnections.get(element.getWorkflowNodeName());

        Object model;

        try {
            model = modelFunction.apply(
                ParametersFactory.create(element.getParameters()),
                ParametersFactory.create(connection == null ? Map.of() : connection.getParameters()),
                false);
        } catch (Exception exception) {
            throw new IllegalStateException(
                "Unable to initialize the model '%s'".formatted(element.getWorkflowNodeName()), exception);
        }

        if (!(model instanceof ChatModel chatModel)) {
            String returnedType = model == null ? "null" : model.getClass()
                .getName();

            throw new IllegalArgumentException(
                "MODEL child '%s' on component '%s' v%s returned %s; Task Tool requires a ChatModel. Attach a chat-capable model."
                    .formatted(
                        element.getClusterElementName(), element.getComponentName(),
                        element.getComponentVersion(), returnedType));
        }

        Optional<ClusterElementCallTarget> clusterElementCallTarget = ClusterElementCallTarget.of(context);

        if (clusterElementCallTarget.isEmpty()) {
            return agentGuardrails.guard(chatModel, false);
        }

        return agentGuardrails.guard(
            new ClusterElementFailureAttributingChatModel(
                chatModel, element.getWorkflowNodeName(), element.getComponentName(), clusterElementCallTarget.get()),
            false);
    }
}
