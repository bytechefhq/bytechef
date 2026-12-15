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
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.util.AiAgentToolInputUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.exception.AbstractException;
import java.util.List;
import java.util.Map;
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

    private AiAgentElementChecks() {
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
