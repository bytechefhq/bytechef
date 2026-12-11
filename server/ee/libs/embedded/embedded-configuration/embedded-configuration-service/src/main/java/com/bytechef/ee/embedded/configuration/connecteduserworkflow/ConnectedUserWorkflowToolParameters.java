/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserWorkflowToolParameters {

    private static final String FROM_AI = "fromAi(";
    private static final String LIST_WORKFLOWS_TYPE = "connectedUserWorkflow/v1/listWorkflows";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final List<String> LIST_WORKFLOWS_PARAMETERS = List.of("group");
    private static final List<String> TARGET_PARAMETERS = List.of("group", "finalStepType");
    private static final String TOOL_TYPE_PREFIX = "connectedUserWorkflow/v1/";
    private static final String TYPE = "type";

    private ConnectedUserWorkflowToolParameters() {
    }

    public static void checkTargetIsFixed(Workflow agentWorkflow) {
        checkTargetIsFixed(JsonUtils.readMap(agentWorkflow.getDefinition()));
    }

    private static void checkTargetIsFixed(Object value) {
        if (value instanceof Map<?, ?> map) {
            if (map.get(TYPE) instanceof String type && type.startsWith(TOOL_TYPE_PREFIX)) {
                checkTool(map, type);
            }

            for (Object mapValue : map.values()) {
                checkTargetIsFixed(mapValue);
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                checkTargetIsFixed(item);
            }
        }
    }

    private static void checkTool(Map<?, ?> tool, String type) {
        Map<?, ?> parameters = tool.get(PARAMETERS) instanceof Map<?, ?> parameterMap ? parameterMap : Map.of();

        List<String> requiredParameters = LIST_WORKFLOWS_TYPE.equals(type)
            ? LIST_WORKFLOWS_PARAMETERS : TARGET_PARAMETERS;

        for (String requiredParameter : requiredParameters) {
            if (!(parameters.get(requiredParameter) instanceof String parameterValue) ||
                StringUtils.isBlank(parameterValue) || parameterValue.contains(FROM_AI)) {

                throw new ConfigurationException(
                    "Set " + requiredParameter + " of " + tool.get(NAME) +
                        " in the agent workflow. The model must not choose it.",
                    ConnectedUserWorkflowErrorType.TOOL_NOT_CONFIGURED);
            }
        }
    }
}
