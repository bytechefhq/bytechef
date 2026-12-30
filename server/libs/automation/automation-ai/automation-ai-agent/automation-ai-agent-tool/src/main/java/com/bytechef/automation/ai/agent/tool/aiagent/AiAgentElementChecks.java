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

package com.bytechef.automation.ai.agent.tool.aiagent;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.util.AiAgentToolInputUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.exception.AbstractException;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class AiAgentElementChecks {

    private static final String MODEL_PARAM_MODEL = "model";
    private static final String MODEL_PARAM_PROVIDER = "provider";
    private static final String TOOL_PARAM_ACTION_NAME = "actionName";
    private static final String TOOL_PARAM_COMPONENT_NAME = "componentName";
    private static final String TOOL_PARAM_COMPONENT_VERSION = "componentVersion";

    private static final String APPROVAL_LOCK_ERROR =
        "This agent limits who can answer its approvals, so a person has to make this change on the Agents page.";
    private static final String MCP_PERMISSIONS_HINT =
        " Send toolFilterType, knownReadOnlyTools, toolPermissions and both default permissions as getAiAgent " +
            "returns them. You may only make a permission stricter.";
    private static final Set<String> MCP_PERMISSION_PARAMS = Set.of(
        McpToolPermissions.KNOWN_READ_ONLY_TOOLS, McpToolPermissions.READ_ONLY_TOOLS_PERMISSION,
        McpToolPermissions.TOOL_FILTER_TYPE, McpToolPermissions.TOOL_PERMISSIONS,
        McpToolPermissions.WRITE_TOOLS_PERMISSION);

    private AiAgentElementChecks() {
    }

    static @Nullable String approvalLockDeleteError(AiAgentDTO agent, AiAgentElement element) {
        if (!agent.hasRespondents()) {
            return null;
        }

        String kind = element.getKind();

        if (AiAgentElement.KIND_APPROVAL_GATE.equals(kind) || AiAgentElement.KIND_APPROVAL_TOOL.equals(kind)) {
            return APPROVAL_LOCK_ERROR;
        }

        if (!AiAgentElement.KIND_TOOL.equals(kind)) {
            return null;
        }

        Map<String, ?> parameters = element.getParameters();

        return isApprovalRequired(parameters) || isMcpServerThatCanAsk(parameters) ? APPROVAL_LOCK_ERROR : null;
    }

    static @Nullable String approvalLockUpdateError(
        AiAgentDTO agent, AiAgentElement element, @Nullable Map<String, Object> parameters,
        @Nullable Long connectionId) {

        if (!agent.hasRespondents() || !AiAgentElement.KIND_TOOL.equals(element.getKind())) {
            return null;
        }

        Map<String, ?> savedParameters = element.getParameters();
        boolean mcpServerWithPermissions = isMcpServerWithPermissions(savedParameters);

        if (parameters != null) {
            if (isApprovalRequired(savedParameters) && !isApprovalRequired(parameters)) {
                return mcpServerWithPermissions ? APPROVAL_LOCK_ERROR + MCP_PERMISSIONS_HINT : APPROVAL_LOCK_ERROR;
            }

            if (mcpServerWithPermissions && isLooserMcpServer(savedParameters, parameters)) {
                return APPROVAL_LOCK_ERROR + MCP_PERMISSIONS_HINT;
            }
        }

        if (mcpServerWithPermissions && connectionId != null &&
            !Objects.equals(connectionId, element.getConnectionId())) {

            return APPROVAL_LOCK_ERROR;
        }

        return null;
    }

    static @Nullable String parametersError(String kind, @Nullable Map<String, Object> parameters) {
        if (AiAgentElement.KIND_MODEL.equals(kind) && !isModelReference(parameters)) {
            return "A MODEL element requires parameters.provider, the model component's name such as " +
                "\"anthropic\" or \"openAi\", and parameters.model, the model id; put any other model " +
                "settings in parameters.parameters";
        }

        if (AiAgentElement.KIND_TOOL.equals(kind) && !isToolReference(parameters)) {
            return "A TOOL element requires parameters componentName, componentVersion and actionName; find " +
                "them with searchAiAgentTools and pass them unchanged";
        }

        return null;
    }

    static List<String> getModelFilledInputNames(AiAgentElement element) {
        if (!AiAgentElement.KIND_TOOL.equals(element.getKind())) {
            return List.of();
        }

        return AiAgentToolInputUtils.getModelFilledInputNames(
            MapUtils.getMap(element.getParameters(), AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of()));
    }

    static String getErrorDetail(RuntimeException exception) {
        String errorDetail = ToolErrors.toUserFacingDetail(exception);

        return isUnknownTool(exception)
            ? errorDetail + " Find the tool with searchAiAgentTools and pass the componentName, componentVersion and " +
                "actionName it returns."
            : errorDetail;
    }

    private static Map<String, ?> getToolParameters(Map<String, ?> parameters) {
        return parameters.get(AiAgentConstants.TOOL_PARAM_PARAMETERS) instanceof Map<?, ?>
            ? MapUtils.getMap(parameters, AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of()) : Map.of();
    }

    private static boolean isApprovalRequired(Map<String, ?> parameters) {
        return Boolean.TRUE.equals(parameters.get(AiAgentConstants.TOOL_PARAM_REQUIRES_APPROVAL));
    }

    private static boolean isMcpServerThatCanAsk(Map<String, ?> parameters) {
        if (!isMcpServerWithPermissions(parameters)) {
            return false;
        }

        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(getToolParameters(parameters));

        return mcpToolPermissions.canAsk();
    }

    private static boolean isMcpServerWithPermissions(Map<String, ?> parameters) {
        return parameters.get(TOOL_PARAM_COMPONENT_NAME) instanceof String componentName &&
            parameters.get(TOOL_PARAM_ACTION_NAME) instanceof String actionName &&
            McpToolPermissions.isMcpClientElement(componentName, actionName) &&
            McpToolPermissions.isPermissionsMode(getToolParameters(parameters));
    }

    private static boolean isLooserMcpServer(Map<String, ?> savedParameters, Map<String, ?> parameters) {
        if (!isSameTool(savedParameters, parameters) || !isMcpServerWithPermissions(parameters)) {
            return true;
        }

        if (parameters.get(AiAgentConstants.TOOL_PARAM_MODEL_FILLED_INPUTS) instanceof Collection<?> modelFilledInputs
            && modelFilledInputs.stream()
                .anyMatch(MCP_PERMISSION_PARAMS::contains)) {

            return true;
        }

        Map<String, ?> savedToolParameters = getToolParameters(savedParameters);
        Map<String, ?> toolParameters = getToolParameters(parameters);

        McpToolPermissions savedPermissions = McpToolPermissions.of(savedToolParameters);
        McpToolPermissions permissions = McpToolPermissions.of(toolParameters);

        return !isFixedPermission(toolParameters.get(McpToolPermissions.READ_ONLY_TOOLS_PERMISSION), true) ||
            !isFixedPermission(toolParameters.get(McpToolPermissions.WRITE_TOOLS_PERMISSION), true) ||
            isLooser(savedPermissions.getReadOnlyToolsPermission(), permissions.getReadOnlyToolsPermission()) ||
            isLooser(savedPermissions.getWriteToolsPermission(), permissions.getWriteToolsPermission()) ||
            !hasSameNames(
                savedToolParameters.get(McpToolPermissions.KNOWN_READ_ONLY_TOOLS),
                toolParameters.get(McpToolPermissions.KNOWN_READ_ONLY_TOOLS))
            ||
            hasLooserToolPermission(
                savedPermissions, savedToolParameters.get(McpToolPermissions.TOOL_PERMISSIONS),
                toolParameters.get(McpToolPermissions.TOOL_PERMISSIONS));
    }

    private static boolean hasLooserToolPermission(
        McpToolPermissions savedPermissions, @Nullable Object savedValue, @Nullable Object value) {

        Map<?, ?> toolPermissions = Map.of();

        if (value instanceof Map<?, ?> map) {
            toolPermissions = map;
        } else if (value != null) {
            return true;
        }

        Map<?, ?> savedToolPermissions = savedValue instanceof Map<?, ?> map ? map : Map.of();

        for (Object toolName : savedToolPermissions.keySet()) {
            if (!toolPermissions.containsKey(toolName)) {
                return true;
            }
        }

        McpToolPermission readOnlyToolsPermission = savedPermissions.getReadOnlyToolsPermission();
        McpToolPermission writeToolsPermission = savedPermissions.getWriteToolsPermission();

        McpToolPermission stricterPermission = readOnlyToolsPermission.isStricterThan(writeToolsPermission)
            ? readOnlyToolsPermission : writeToolsPermission;

        for (Map.Entry<?, ?> entry : toolPermissions.entrySet()) {
            Object toolName = entry.getKey();
            boolean savedEntry = savedToolPermissions.containsKey(toolName);

            McpToolPermission savedPermission = savedEntry
                ? McpToolPermission.of(savedToolPermissions.get(toolName)) : stricterPermission;

            if (!isFixedPermission(entry.getValue(), false) || !savedEntry && isExpression(toolName) ||
                isLooser(savedPermission, McpToolPermission.of(entry.getValue()))) {

                return true;
            }
        }

        return false;
    }

    private static boolean hasSameNames(@Nullable Object savedValue, @Nullable Object value) {
        Collection<?> names = List.of();

        if (value instanceof Collection<?> collection) {
            names = collection;
        } else if (value != null) {
            return false;
        }

        Collection<?> savedNames = savedValue instanceof Collection<?> collection ? collection : List.of();

        return new HashSet<>(savedNames).equals(new HashSet<>(names));
    }

    private static boolean isExpression(Object value) {
        String text = String.valueOf(value);

        return text.startsWith("=") || text.contains("${");
    }

    private static boolean isFixedPermission(@Nullable Object value, boolean unsetAllowed) {
        if (value == null) {
            return unsetAllowed;
        }

        McpToolPermission mcpToolPermission = McpToolPermission.of(value);

        return Objects.equals(mcpToolPermission.getValue(), value);
    }

    private static boolean isLooser(McpToolPermission savedPermission, McpToolPermission permission) {
        return savedPermission.isStricterThan(permission);
    }

    private static boolean isSameTool(Map<String, ?> savedParameters, Map<String, ?> parameters) {
        return Objects.equals(
            savedParameters.get(TOOL_PARAM_COMPONENT_NAME), parameters.get(TOOL_PARAM_COMPONENT_NAME)) &&
            Objects.equals(savedParameters.get(TOOL_PARAM_ACTION_NAME), parameters.get(TOOL_PARAM_ACTION_NAME)) &&
            Objects.equals(
                MapUtils.getInteger(savedParameters, TOOL_PARAM_COMPONENT_VERSION),
                MapUtils.getInteger(parameters, TOOL_PARAM_COMPONENT_VERSION));
    }

    private static boolean isUnknownTool(RuntimeException exception) {
        return exception instanceof AbstractException abstractException
            && abstractException.getEntityClass() == AiAgentErrorType.UNKNOWN_TOOL.getErrorClass()
            && abstractException.getErrorKey() == AiAgentErrorType.UNKNOWN_TOOL.getErrorKey();
    }

    private static boolean isModelReference(@Nullable Map<String, Object> parameters) {
        if (parameters == null) {
            return false;
        }

        return parameters.get(MODEL_PARAM_PROVIDER) instanceof String provider && !provider.isBlank() &&
            parameters.get(MODEL_PARAM_MODEL) instanceof String model && !model.isBlank();
    }

    private static boolean isToolReference(@Nullable Map<String, Object> parameters) {
        if (parameters == null) {
            return false;
        }

        return parameters.get(TOOL_PARAM_COMPONENT_NAME) instanceof String componentName && !componentName.isBlank() &&
            parameters.get(TOOL_PARAM_COMPONENT_VERSION) instanceof Number &&
            parameters.get(TOOL_PARAM_ACTION_NAME) instanceof String actionName && !actionName.isBlank();
    }
}
