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

package com.bytechef.component.ai.llm.facade;

import static com.bytechef.component.ai.llm.constant.LLMConstants.SUBAGENT_CONVERSATION_ID;
import static com.bytechef.platform.component.definition.ApprovalComponentDefinition.REQUEST_APPROVAL;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ai.llm.util.ToolInputDescriptionUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.ai.tool.facade.AbstractToolFacade;
import com.bytechef.platform.ai.tool.util.FromAiInputSchemaUtils;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.stereotype.Component;

/**
 * @author Matija Petanjek
 */
@Component
public class AiAgentToolFacade extends AbstractToolFacade {

    private static final String APPROVAL = "approval";
    private static final String FIXED_INPUTS_NOTE = "\n\nThese inputs are already set and cannot be changed: ";

    private final ClusterElementDefinitionService clusterElementDefinitionService;

    @SuppressFBWarnings("EI")
    public AiAgentToolFacade(
        ClusterElementDefinitionService clusterElementDefinitionService, Evaluator evaluator) {

        super(evaluator);

        this.clusterElementDefinitionService = clusterElementDefinitionService;
    }

    public ToolCallback getFunctionToolCallback(
        ClusterElement clusterElement, @Nullable ComponentConnection componentConnection, ActionContext context) {

        ClusterElementDefinition clusterElementDefinition =
            clusterElementDefinitionService.getClusterElementDefinition(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName());

        Map<String, ?> toolParameters = clusterElement.getParameters();

        List<FromAiResult> fromAiResults = extractFromAiResults(toolParameters);

        FunctionToolCallback.Builder<Map<String, Object>, Object> builder = FunctionToolCallback.builder(
            getToolName(clusterElementDefinition.getComponentName(), clusterElementDefinition.getName(),
                toolParameters),
            getFromAiToolCallbackFunction(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElementDefinition.getName(), toolParameters, componentConnection, context))
            .inputType(Map.class)
            .inputSchema(FromAiInputSchemaUtils.generateInputSchema(fromAiResults));

        String toolDescription = getToolDescription(clusterElement, clusterElementDefinition);

        if (toolDescription != null) {
            builder.description(toolDescription);
        }

        return builder.build();
    }

    public ToolCallback getFunctionToolCallback(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context) {

        ClusterElementDefinition clusterElementDefinition =
            clusterElementDefinitionService.getClusterElementDefinition(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName());

        Map<String, ?> toolParameters = clusterElement.getParameters();

        List<FromAiResult> fromAiResults = extractFromAiResults(toolParameters);

        FunctionToolCallback.Builder<Map<String, Object>, Object> builder = FunctionToolCallback.builder(
            getToolName(clusterElementDefinition.getComponentName(), clusterElementDefinition.getName(),
                toolParameters),
            getMultipleConnectionsToolCallbackFunction(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElementDefinition.getName(), toolParameters, clusterElement.getExtensions(),
                componentConnections, subagentConversationId, context))
            .inputType(Map.class)
            .inputSchema(FromAiInputSchemaUtils.generateInputSchema(fromAiResults));

        String toolDescription = getToolDescription(clusterElement, clusterElementDefinition);

        if (toolDescription != null) {
            builder.description(toolDescription);
        }

        return builder.build();
    }

    public Map<String, Object> resolveToolParameters(Map<String, ?> parameters, Map<String, Object> request) {
        Map<String, Object> modelRequest = removeSubagentConversationId(request);

        Map<String, Object> resolvedParameters = new HashMap<>();

        for (Map.Entry<String, ?> entry : parameters.entrySet()) {
            resolvedParameters.put(entry.getKey(), resolveParameterValue(entry.getValue(), modelRequest));
        }

        return MapUtils.concat(modelRequest, resolvedParameters);
    }

    private static @Nullable String getToolDescription(
        ClusterElement clusterElement, ClusterElementDefinition clusterElementDefinition) {

        String toolDescription = getToolDescription(clusterElement.getParameters(), clusterElement.getExtensions());

        if (toolDescription == null) {
            toolDescription = clusterElementDefinition.getDescription();
        }

        List<String> fixedInputNames = ToolInputDescriptionUtils.getFixedInputNames(
            clusterElement, clusterElementDefinition);

        if (fixedInputNames.isEmpty()) {
            return toolDescription;
        }

        return StringUtils.defaultString(toolDescription) + FIXED_INPUTS_NOTE + String.join(", ", fixedInputNames);
    }

    private Function<Map<String, Object>, Object> getFromAiToolCallbackFunction(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> parameters,
        @Nullable ComponentConnection componentConnection, ActionContext context) {

        return request -> {
            Map<String, Object> toolParameters = resolveToolParameters(parameters, request);

            if (context instanceof ActionContextAware actionContextAware) {
                return clusterElementDefinitionService.executeTool(
                    componentName, componentVersion, clusterElementName, toolParameters, componentConnection,
                    actionContextAware);
            }

            return clusterElementDefinitionService.executeTool(
                componentName, componentVersion, clusterElementName, toolParameters, componentConnection, null, null,
                context.isEditorEnvironment());
        };
    }

    private Function<Map<String, Object>, Object> getMultipleConnectionsToolCallbackFunction(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> parameters,
        Map<String, ?> extensions, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context) {

        return request -> {
            Map<String, Object> toolParameters = new HashMap<>(resolveToolParameters(parameters, request));

            if (subagentConversationId != null) {
                toolParameters.put(SUBAGENT_CONVERSATION_ID, subagentConversationId);
            }

            if (APPROVAL.equals(componentName) && REQUEST_APPROVAL.equals(clusterElementName)) {
                setConfiguredRespondents(toolParameters, parameters);
            }

            if (context instanceof ActionContextAware actionContextAware) {
                return clusterElementDefinitionService.executeTool(
                    componentName, componentVersion, clusterElementName, toolParameters, extensions,
                    componentConnections, actionContextAware);
            }

            if (context.isEditorEnvironment() && APPROVAL.equals(componentName) &&
                REQUEST_APPROVAL.equals(clusterElementName)) {

                clusterElementDefinitionService.checkToolEnabled(componentName, componentVersion, clusterElementName);

                String message = "An agent that another agent calls cannot pause for an approval";

                throw new ToolSuspensionException(message, new IllegalStateException(message));
            }

            return clusterElementDefinitionService.executeTool(
                componentName, componentVersion, clusterElementName, toolParameters, extensions, componentConnections,
                null, null, context.isEditorEnvironment());
        };
    }

    private static Map<String, Object> removeSubagentConversationId(Map<String, Object> request) {
        Map<String, Object> modelRequest = new HashMap<>(request);

        modelRequest.remove(SUBAGENT_CONVERSATION_ID);

        return modelRequest;
    }

    private static void setConfiguredRespondents(Map<String, Object> toolParameters, Map<String, ?> parameters) {
        if (parameters.containsKey(Respondents.RESPONDENTS)) {
            toolParameters.put(Respondents.RESPONDENTS, parameters.get(Respondents.RESPONDENTS));
        } else {
            toolParameters.remove(Respondents.RESPONDENTS);
        }
    }
}
