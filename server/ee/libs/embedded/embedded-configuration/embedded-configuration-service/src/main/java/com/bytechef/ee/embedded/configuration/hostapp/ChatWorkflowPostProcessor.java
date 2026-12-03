/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ChatWorkflowPostProcessor {

    public static final String CHAT_ID_INPUT = "chatId";
    public static final String DELIVERY_URL_INPUT = "deliveryUrl";
    public static final String SIGNING_SECRET_INPUT = "signingSecret";

    private static final List<String> TARGET_INPUTS = List.of(CHAT_ID_INPUT, DELIVERY_URL_INPUT, SIGNING_SECRET_INPUT);
    private static final List<String> PROTECTED_INPUTS = List.of(DELIVERY_URL_INPUT, SIGNING_SECRET_INPUT);

    private static final Pattern CONTEXT_REFERENCE_PATTERN = Pattern.compile("#(root|this)\\b");
    private static final Pattern ROOT_INDEXER_PATTERN = Pattern.compile("(^|[^\\w\\])}?!^$\\s])\\s*\\[");
    private static final Pattern STRING_LITERAL_PATTERN = Pattern.compile("'(?:[^']|'')*'");
    private static final String COMPUTED_NAME_MESSAGE = "A step may read workflow values only by their name.";
    private static final String EXPRESSION_PREFIX = "=";
    private static final String FINISHED_TEXT = "The workflow finished.";
    private static final String INPUTS = "inputs";
    private static final String INTERNAL_ONLY = "internalOnly";
    private static final String LABEL = "label";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final String POST_MESSAGE_LABEL = "Post the result to the chat";
    private static final String POST_MESSAGE_NAME_PREFIX = "postMessage_";
    private static final String REQUIRED = "required";
    private static final String SELECTION_OPERATORS = "?!^$";
    private static final String STRING = "string";
    private static final String TASKS = "tasks";
    private static final String TEXT = "text";
    private static final String THIS = "this";
    private static final String TYPE = "type";

    private ChatWorkflowPostProcessor() {
    }

    public static String ensurePostMessageStep(String definition, String postMessageType) {
        Objects.requireNonNull(postMessageType, "postMessageType");

        Map<String, Object> definitionMap = new LinkedHashMap<>(JsonUtils.readMap(definition));

        List<Map<String, Object>> tasks = new ArrayList<>();

        if (definitionMap.get(TASKS) instanceof List<?> taskList) {
            for (Object task : taskList) {
                if (task instanceof Map<?, ?> taskMap) {
                    tasks.add(withTarget(taskMap, postMessageType));
                }
            }
        }

        if (tasks.isEmpty() || !isPostMessageTask(tasks.getLast(), postMessageType)) {
            tasks.add(createPostMessageTask(tasks, postMessageType));
        }

        definitionMap.put(TASKS, tasks);
        definitionMap.put(INPUTS, withTargetInputs(definitionMap.get(INPUTS)));

        checkProtectedInputsNotUsed(definitionMap, postMessageType);

        return JsonUtils.write(definitionMap);
    }

    private static void checkProtectedInputsNotUsed(Map<String, Object> definitionMap, String postMessageType) {
        Map<String, Object> checkedDefinitionMap = new LinkedHashMap<>(definitionMap);

        checkedDefinitionMap.remove(INPUTS);

        List<Map<String, Object>> checkedTasks = new ArrayList<>();

        if (definitionMap.get(TASKS) instanceof List<?> taskList) {
            for (Object task : taskList) {
                if (!(task instanceof Map<?, ?> taskMap)) {
                    continue;
                }

                Map<String, Object> taskCopy = copy(taskMap);

                if (isPostMessageTask(taskCopy, postMessageType)) {
                    taskCopy.put(PARAMETERS, withoutTargetParameters(taskCopy.get(PARAMETERS)));
                }

                checkedTasks.add(taskCopy);
            }
        }

        checkedDefinitionMap.put(TASKS, checkedTasks);

        checkNoComputedNames(checkedDefinitionMap);

        String checkedDefinition = JsonUtils.write(checkedDefinitionMap);

        for (String protectedInput : PROTECTED_INPUTS) {
            Pattern pattern = Pattern.compile("\\b" + protectedInput + "\\b");

            Matcher matcher = pattern.matcher(checkedDefinition);

            if (matcher.find()) {
                throw new ConfigurationException(
                    "Only the step that posts to the chat may use the " + protectedInput + " input.",
                    ChatWorkflowErrorType.PROTECTED_INPUT_USED);
            }
        }
    }

    private static void checkNoComputedNames(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Object mapValue : map.values()) {
                checkNoComputedNames(mapValue);
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                checkNoComputedNames(item);
            }
        } else if (value instanceof String string && string.startsWith(EXPRESSION_PREFIX)) {
            Matcher stringLiteralMatcher = STRING_LITERAL_PATTERN.matcher(string.substring(1));

            String expression = stringLiteralMatcher.replaceAll("''");

            Matcher contextReferenceMatcher = CONTEXT_REFERENCE_PATTERN.matcher(expression);

            while (contextReferenceMatcher.find()) {
                boolean thisReference = THIS.equals(contextReferenceMatcher.group(1));

                if (!thisReference || !isInsideSelection(expression, contextReferenceMatcher.start())) {
                    throw new ConfigurationException(
                        COMPUTED_NAME_MESSAGE, ChatWorkflowErrorType.PROTECTED_INPUT_USED);
                }
            }

            Matcher rootIndexerMatcher = ROOT_INDEXER_PATTERN.matcher(expression);

            if (rootIndexerMatcher.find()) {
                throw new ConfigurationException(COMPUTED_NAME_MESSAGE, ChatWorkflowErrorType.PROTECTED_INPUT_USED);
            }
        }
    }

    private static boolean isInsideSelection(String expression, int index) {
        Deque<Boolean> selectionBrackets = new ArrayDeque<>();

        for (int position = 0; position < index; position++) {
            char character = expression.charAt(position);

            if (character == '[') {
                char previousCharacter = position > 0 ? expression.charAt(position - 1) : ' ';

                selectionBrackets.push(SELECTION_OPERATORS.indexOf(previousCharacter) >= 0);
            } else if (character == ']' && !selectionBrackets.isEmpty()) {
                selectionBrackets.pop();
            }
        }

        return selectionBrackets.contains(true);
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> mapCopy = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            mapCopy.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        return mapCopy;
    }

    private static Map<String, Object> createPostMessageTask(
        List<Map<String, Object>> tasks, String postMessageType) {

        Map<String, Object> parameters = new LinkedHashMap<>();

        putTargetParameters(parameters);

        parameters.put(TEXT, tasks.isEmpty() ? FINISHED_TEXT : "${" + getName(tasks.getLast()) + "}");

        Map<String, Object> task = new LinkedHashMap<>();

        task.put(LABEL, POST_MESSAGE_LABEL);
        task.put(NAME, getUniquePostMessageName(tasks));
        task.put(PARAMETERS, parameters);
        task.put(TYPE, postMessageType);

        return task;
    }

    private static Map<String, Object> createTargetInput(String name) {
        Map<String, Object> input = new LinkedHashMap<>();

        input.put(NAME, name);
        input.put(LABEL, name);
        input.put(TYPE, STRING);
        input.put(REQUIRED, false);
        input.put(INTERNAL_ONLY, true);

        return input;
    }

    private static String getName(Map<String, Object> task) {
        return String.valueOf(task.get(NAME));
    }

    private static String getUniquePostMessageName(List<Map<String, Object>> tasks) {
        Set<String> names = new HashSet<>();

        for (Map<String, Object> task : tasks) {
            names.add(getName(task));
        }

        int index = 1;

        while (names.contains(POST_MESSAGE_NAME_PREFIX + index)) {
            index++;
        }

        return POST_MESSAGE_NAME_PREFIX + index;
    }

    private static boolean isPostMessageTask(Map<?, ?> task, String postMessageType) {
        return postMessageType.equals(task.get(TYPE));
    }

    private static void putTargetParameters(Map<String, Object> parameters) {
        for (String targetInput : TARGET_INPUTS) {
            parameters.put(targetInput, "${" + targetInput + "}");
        }
    }

    private static Map<String, Object> withTarget(Map<?, ?> task, String postMessageType) {
        Map<String, Object> taskCopy = copy(task);

        if (!isPostMessageTask(taskCopy, postMessageType)) {
            return taskCopy;
        }

        Map<String, Object> parameters = new LinkedHashMap<>();

        if (taskCopy.get(PARAMETERS) instanceof Map<?, ?> parameterMap) {
            parameters.putAll(copy(parameterMap));
        }

        putTargetParameters(parameters);

        taskCopy.put(PARAMETERS, parameters);

        return taskCopy;
    }

    private static Map<String, Object> withoutTargetParameters(Object parameters) {
        Map<String, Object> otherParameters = new LinkedHashMap<>();

        if (parameters instanceof Map<?, ?> parameterMap) {
            otherParameters.putAll(copy(parameterMap));
        }

        for (String targetInput : TARGET_INPUTS) {
            otherParameters.remove(targetInput);
        }

        return otherParameters;
    }

    private static List<Map<String, Object>> withTargetInputs(Object inputs) {
        List<Map<String, Object>> targetInputs = new ArrayList<>();

        if (inputs instanceof List<?> inputList) {
            for (Object input : inputList) {
                if (input instanceof Map<?, ?> inputMap
                    && !TARGET_INPUTS.contains(String.valueOf(inputMap.get(NAME)))) {
                    targetInputs.add(copy(inputMap));
                }
            }
        }

        for (String targetInput : TARGET_INPUTS) {
            targetInputs.add(createTargetInput(targetInput));
        }

        return targetInputs;
    }
}
