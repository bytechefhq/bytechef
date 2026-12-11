/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserWorkflowPostProcessor {

    public static final String GROUP_INPUT = "connectedUserWorkflowGroup";
    public static final String GROUP_PARAMETER = "group";
    public static final String RESULT_PARAMETER = "result";

    private static final String FINAL_STEP_LABEL = "Send the result";
    private static final String FINAL_STEP_NAME_PREFIX = "finalStep_";
    private static final String FINISHED_RESULT = "The workflow finished.";
    private static final String GROUP_REFERENCE = "${" + GROUP_INPUT + "}";
    private static final String INPUTS = "inputs";
    private static final String INTERNAL_ONLY = "internalOnly";
    private static final String LABEL = "label";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final String REQUIRED = "required";
    private static final String STRING = "string";
    private static final String TASKS = "tasks";
    private static final String TYPE = "type";

    private ConnectedUserWorkflowPostProcessor() {
    }

    public static String ensureFinalStep(String definition, String finalStepType) {
        Objects.requireNonNull(finalStepType, "finalStepType");

        Map<String, Object> definitionMap = new LinkedHashMap<>(JsonUtils.readMap(definition));

        List<Map<String, Object>> tasks = new ArrayList<>();

        if (definitionMap.get(TASKS) instanceof List<?> taskList) {
            for (Object task : taskList) {
                if (task instanceof Map<?, ?> taskMap) {
                    tasks.add(withGroup(taskMap, finalStepType));
                }
            }
        }

        if (tasks.isEmpty() || !isFinalStep(tasks.getLast(), finalStepType)) {
            tasks.add(createFinalStep(tasks, finalStepType));
        }

        definitionMap.put(TASKS, tasks);
        definitionMap.put(INPUTS, withGroupInput(definitionMap.get(INPUTS)));

        return JsonUtils.write(definitionMap);
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> mapCopy = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            mapCopy.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        return mapCopy;
    }

    private static Map<String, Object> createFinalStep(List<Map<String, Object>> tasks, String finalStepType) {
        Map<String, Object> parameters = new LinkedHashMap<>();

        parameters.put(GROUP_PARAMETER, GROUP_REFERENCE);
        parameters.put(RESULT_PARAMETER, tasks.isEmpty() ? FINISHED_RESULT : "${" + getName(tasks.getLast()) + "}");

        Map<String, Object> task = new LinkedHashMap<>();

        task.put(LABEL, FINAL_STEP_LABEL);
        task.put(NAME, getUniqueFinalStepName(tasks));
        task.put(PARAMETERS, parameters);
        task.put(TYPE, finalStepType);

        return task;
    }

    private static Map<String, Object> createGroupInput() {
        Map<String, Object> input = new LinkedHashMap<>();

        input.put(NAME, GROUP_INPUT);
        input.put(LABEL, GROUP_INPUT);
        input.put(TYPE, STRING);
        input.put(REQUIRED, false);
        input.put(INTERNAL_ONLY, true);

        return input;
    }

    private static String getName(Map<String, Object> task) {
        return String.valueOf(task.get(NAME));
    }

    private static String getUniqueFinalStepName(List<Map<String, Object>> tasks) {
        Set<String> names = new HashSet<>();

        for (Map<String, Object> task : tasks) {
            names.add(getName(task));
        }

        int index = 1;

        while (names.contains(FINAL_STEP_NAME_PREFIX + index)) {
            index++;
        }

        return FINAL_STEP_NAME_PREFIX + index;
    }

    private static boolean isFinalStep(Map<?, ?> task, String finalStepType) {
        return finalStepType.equals(task.get(TYPE));
    }

    private static Map<String, Object> withGroup(Map<?, ?> task, String finalStepType) {
        Map<String, Object> taskCopy = copy(task);

        if (!isFinalStep(taskCopy, finalStepType)) {
            for (Map.Entry<String, Object> entry : taskCopy.entrySet()) {
                entry.setValue(withNestedGroups(entry.getValue(), finalStepType));
            }

            return taskCopy;
        }

        Map<String, Object> parameters = new LinkedHashMap<>();

        if (taskCopy.get(PARAMETERS) instanceof Map<?, ?> parameterMap) {
            parameters.putAll(copy(parameterMap));
        }

        parameters.put(GROUP_PARAMETER, GROUP_REFERENCE);

        taskCopy.put(PARAMETERS, parameters);

        return taskCopy;
    }

    private static List<Map<String, Object>> withGroupInput(Object inputs) {
        List<Map<String, Object>> groupInputs = new ArrayList<>();

        if (inputs instanceof List<?> inputList) {
            for (Object input : inputList) {
                if (input instanceof Map<?, ?> inputMap && !GROUP_INPUT.equals(String.valueOf(inputMap.get(NAME)))) {
                    groupInputs.add(copy(inputMap));
                }
            }
        }

        groupInputs.add(createGroupInput());

        return groupInputs;
    }

    private static Object withNestedGroups(Object value, String finalStepType) {
        if (value instanceof Map<?, ?> map) {
            return withGroup(map, finalStepType);
        }

        if (value instanceof List<?> list) {
            List<Object> listCopy = new ArrayList<>();

            for (Object item : list) {
                listCopy.add(withNestedGroups(item, finalStepType));
            }

            return listCopy;
        }

        return value;
    }
}
