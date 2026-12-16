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

package com.bytechef.platform.component.tool;

import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.component.exception.ComponentErrorType;
import com.bytechef.platform.component.tool.ComponentTools.ActionDetailedInfo;
import com.bytechef.platform.component.tool.ComponentTools.ActionMinimalInfo;
import com.bytechef.platform.component.tool.ComponentTools.TriggerDetailedInfo;
import com.bytechef.platform.component.tool.ComponentTools.TriggerMinimalInfo;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools.TaskDispatcherInfo;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools.TaskDispatcherMinimalInfo;
import com.bytechef.platform.workflow.validator.WorkflowValidator;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Marko Kriskovic
 */
@Component
public class TaskTools {

    private static final Logger log = LoggerFactory.getLogger(TaskTools.class);

    private static final String INVALID_TASK_TYPE =
        "Invalid task type. Must be 'action', 'trigger', 'taskDispatcher', or 'clusterElement'";

    private final ComponentTools componentTools;
    private final TaskDispatcherTools taskDispatcherTools;

    @SuppressFBWarnings("EI")
    public TaskTools(ComponentTools componentTools, TaskDispatcherTools taskDispatcherTools) {
        this.componentTools = componentTools;
        this.taskDispatcherTools = taskDispatcherTools;
    }

    @Tool(
        description = "Get detailed information about a specific task (action, trigger, taskDispatcher, or clusterElement). Returns comprehensive task information based on the type parameter")
    public TaskInfo getTask(
        @ToolParam(
            description = "The type of task: 'action', 'trigger', 'taskDispatcher', or 'clusterElement'") String type,
        @ToolParam(description = "The name of the task to retrieve") String name,
        @ToolParam(
            description = "For actions/triggers: the component name. Not used for taskDispatchers") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(type, componentName, toolContext, ComponentErrorType.GET_COMPONENT);

        try {
            return switch (StringUtils.trim(type.toLowerCase(Locale.ROOT))) {
                case "action" -> {
                    if (componentName == null || StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for action type");
                    }

                    ActionDetailedInfo actionDetailedInfo =
                        componentTools.getAction(componentName, name, version, toolContext);

                    yield new TaskInfo(
                        actionDetailedInfo.name(), actionDetailedInfo.title(), actionDetailedInfo.description(),
                        "action", actionDetailedInfo.componentName(), actionDetailedInfo.properties(),
                        actionDetailedInfo.clusterElements(),
                        actionDetailedInfo.outputProperties());
                }
                case "trigger" -> {
                    if (StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for trigger type");
                    }

                    TriggerDetailedInfo triggerDetailedInfo =
                        componentTools.getTrigger(componentName, name, version, toolContext);

                    yield new TaskInfo(
                        triggerDetailedInfo.name(), triggerDetailedInfo.title(), triggerDetailedInfo.description(),
                        "trigger", triggerDetailedInfo.componentName(), triggerDetailedInfo.properties(), null,
                        triggerDetailedInfo.outputProperties());
                }
                case "taskdispatcher" -> {
                    TaskDispatcherInfo taskDispatcherInfo = taskDispatcherTools.getTaskDispatcher(name, version);

                    yield new TaskInfo(
                        taskDispatcherInfo.name(), taskDispatcherInfo.title(), taskDispatcherInfo.description(),
                        "taskDispatcher", null, taskDispatcherInfo.properties(), null,
                        taskDispatcherInfo.outputProperties());
                }
                case "clusterelement" -> {
                    if (componentName == null || StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for clusterElement type");
                    }

                    ActionDetailedInfo clusterElementInfo = componentTools.getClusterElement(
                        componentName, name, version, toolContext);

                    yield new TaskInfo(
                        clusterElementInfo.name(), clusterElementInfo.title(), clusterElementInfo.description(),
                        "clusterElement", clusterElementInfo.componentName(), clusterElementInfo.properties(),
                        clusterElementInfo.clusterElements(),
                        clusterElementInfo.outputProperties());
                }
                default -> throw new IllegalArgumentException(INVALID_TASK_TYPE);
            };
        } catch (RuntimeException exception) {
            logFailure(exception, "getTask", type, name, componentName, version);

            throw exception;
        }
    }

    @Tool(
        description = "Get all properties of a specific task (action, trigger, or taskDispatcher). Returns a hierarchical list of properties including nested properties")
    public List<PropertyInfo> getTaskProperties(
        @ToolParam(
            description = "The type of task: 'action', 'trigger', 'taskDispatcher', 'clusterElement'") String type,
        @ToolParam(description = "The name of the task to retrieve properties for") String name,
        @ToolParam(
            description = "For actions/triggers: the component name. Not used for taskDispatchers") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(type, componentName, toolContext, ComponentErrorType.GET_PROPERTIES);

        try {
            return resolveTaskProperties(type, name, componentName, version, toolContext);
        } catch (RuntimeException exception) {
            logFailure(exception, "getTaskProperties", type, name, componentName, version);

            throw exception;
        }
    }

    @Tool(
        description = "Get the output property of a specific task (action, trigger, taskDispatcher, or clusterElement). Returns the structure of the output property")
    public PropertyInfo getTaskOutputProperty(
        @ToolParam(
            description = "The type of task: 'action', 'trigger', 'taskDispatcher', or 'clusterElement'") String type,
        @ToolParam(description = "The name of the task to retrieve output properties for") String name,
        @ToolParam(
            required = false,
            description = "For actions/triggers/clusterElements: the component name. Not used for taskDispatchers") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        try {
            return switch (StringUtils.trim(type.toLowerCase(Locale.ROOT))) {
                case "action", "trigger", "clusterelement" -> {
                    if (componentName == null || StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for " + type + " type");
                    }
                    yield componentTools.getOutputProperty(componentName, name, version, toolContext);
                }
                case "taskdispatcher" -> taskDispatcherTools.getTaskDispatcherOutput(name, version);
                default -> throw new IllegalArgumentException(INVALID_TASK_TYPE);
            };
        } catch (RuntimeException exception) {
            logFailure(exception, "getTaskOutputProperty", type, name, componentName, version);

            throw exception;
        }
    }

    @Tool(
        description = "Get the task definition template for a specific task (action, trigger, or taskDispatcher). Returns a JSON template that can be used to configure the task in workflows")
    public String getTaskDefinition(
        @ToolParam(description = "The type of task: 'action', 'trigger', or 'taskDispatcher'") String type,
        @ToolParam(description = "The name of the task to generate definition for") String name,
        @ToolParam(
            description = "For actions/triggers: the component name. Not used for taskDispatchers") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(type, componentName, toolContext, ComponentErrorType.GET_COMPONENT);

        try {
            return switch (StringUtils.trim(type.toLowerCase(Locale.ROOT))) {
                case "action" -> {
                    if (componentName == null || StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for action type");
                    }
                    yield componentTools.getActionDefinition(componentName, name, version, toolContext);
                }
                case "trigger" -> {
                    if (componentName == null || StringUtils.isBlank(componentName)) {
                        throw new IllegalArgumentException("componentName is required for trigger type");
                    }
                    yield componentTools.getTriggerDefinition(componentName, name, version, toolContext);
                }
                case "taskdispatcher" -> taskDispatcherTools.getTaskDispatcherDefinition(name, version);
                default -> throw new IllegalArgumentException(INVALID_TASK_TYPE);
            };
        } catch (RuntimeException exception) {
            logFailure(exception, "getTaskDefinition", type, name, componentName, version);

            throw exception;
        }
    }

    @Tool(
        description = "Instructions for building with task dispatchers")
    public String getTaskDispatcherBuildInstructions(
        @ToolParam(description = "The name of the task dispatcher you want instructions for") String taskDispatcher) {

        StringBuilder builder = new StringBuilder();

        String flowString = taskDispatcherTools.getTaskDispatcherInstructions(taskDispatcher);

        if (flowString != null) {
            builder.append("Whenever you see an array with 'task' type, you can put as may tasks in that array.");
            builder.append("\n");
            builder.append(flowString);
        } else {
            builder.append("There are no build instructions for a task dispatcher with that name. ")
                .append("Call listTasks with the type 'taskDispatcher' for the available names, ")
                .append("and getTaskDefinition for the parameters.");
        }

        return builder.toString();
    }

    @Tool(
        description = "List tasks in the project. Returns a list with their basic information. Can filter by type and limit results")
    public List<TaskMinimalInfo> listTasks(
        @ToolParam(
            required = false,
            description = "Type filter: 'action', 'trigger', 'taskDispatcher', or null for all types") String type,
        @ToolParam(required = false, description = "Limit on number of results returned") Integer limit,
        ToolContext toolContext) {

        try {
            List<TaskMinimalInfo> allTasks = new ArrayList<>();
            String normalizedType = type != null ? StringUtils.trim(type.toLowerCase(Locale.ROOT)) : null;

            boolean includeActions = normalizedType == null || "action".equals(normalizedType);
            boolean includeTriggers = normalizedType == null || "trigger".equals(normalizedType);
            boolean includeTaskDispatchers = normalizedType == null || "taskdispatcher".equals(normalizedType);

            int actionsCount = 0;
            int triggersCount = 0;
            int taskDispatchersCount = 0;

            if (includeActions) {
                List<ActionMinimalInfo> actions = componentTools.listActions(toolContext);

                actionsCount = actions.size();

                for (ActionMinimalInfo action : actions) {
                    allTasks.add(
                        new TaskMinimalInfo(action.name(), action.description(), "action", action.componentName()));
                }
            }

            if (includeTriggers) {
                List<TriggerMinimalInfo> triggers = componentTools.listTriggers(toolContext);

                triggersCount = triggers.size();

                for (TriggerMinimalInfo trigger : triggers) {
                    allTasks.add(
                        new TaskMinimalInfo(trigger.name(), trigger.description(), "trigger", trigger.componentName()));
                }
            }

            if (includeTaskDispatchers) {
                List<TaskDispatcherMinimalInfo> taskDispatcherMinimalInfos = taskDispatcherTools.listTaskDispatchers();
                taskDispatchersCount = taskDispatcherMinimalInfos.size();

                for (TaskDispatcherMinimalInfo taskDispatcherMinimalInfo : taskDispatcherMinimalInfos) {
                    allTasks.add(
                        new TaskMinimalInfo(
                            taskDispatcherMinimalInfo.name(), taskDispatcherMinimalInfo.description(), "taskDispatcher",
                            null));
                }
            }

            allTasks = AllowedComponentNamesUtils.filter(allTasks, TaskMinimalInfo::componentName, toolContext);

            if (limit != null && limit > 0 && allTasks.size() > limit) {
                allTasks = allTasks.subList(0, limit);
            }

            if (log.isDebugEnabled()) {
                String typeFilter = normalizedType != null ? " (filtered by type: " + normalizedType + ")" : "";
                String limitInfo = limit != null ? " (limited to " + limit + ")" : "";

                log.debug(
                    "listTasks({}, {}): Found {} tasks after allow-list filter{}{} (pre-filter type breakdown: {} actions, {} triggers, {} taskDispatchers)",
                    type, limit, allTasks.size(), typeFilter, limitInfo, actionsCount, triggersCount,
                    taskDispatchersCount);
            }

            return allTasks;
        } catch (RuntimeException exception) {
            logFailure(exception, "listTasks", type, limit);

            throw exception;
        }
    }

    @Tool(
        description = "Search tasks across types (actions, triggers, and taskDispatchers). Returns a combined list matching the search query. Can filter by type and limit results")
    public List<TaskMinimalInfo> searchTasks(
        @ToolParam(description = "The search query to match against task names and descriptions") String query,
        @ToolParam(
            required = false,
            description = "Type filter: 'action', 'trigger', 'taskDispatcher', or null for all types") String type,
        @ToolParam(
            required = false, description = "Limit on number of results returned (defaults to 30)") Integer limit,
        ToolContext toolContext) {

        try {
            List<TaskMinimalInfo> matchingTasks = new ArrayList<>();
            String normalizedType = type != null ? StringUtils.trim(type.toLowerCase(Locale.ROOT)) : null;

            boolean includeActions = normalizedType == null || "action".equals(normalizedType);
            boolean includeTriggers = normalizedType == null || "trigger".equals(normalizedType);
            boolean includeTaskDispatchers = normalizedType == null || "taskdispatcher".equals(normalizedType);

            int effectiveLimit = limit != null ? limit : 30;
            int actionsCount = 0;
            int triggersCount = 0;
            int taskDispatchersCount = 0;

            if (includeActions) {
                List<ActionMinimalInfo> matchingActions = componentTools.searchActions(query, toolContext);

                actionsCount = matchingActions.size();

                for (ActionMinimalInfo action : matchingActions) {
                    matchingTasks.add(
                        new TaskMinimalInfo(action.name(), action.description(), "action", action.componentName()));
                }
            }

            if (includeTriggers) {
                List<TriggerMinimalInfo> matchingTriggers = componentTools.searchTriggers(query, toolContext);

                triggersCount = matchingTriggers.size();

                for (TriggerMinimalInfo trigger : matchingTriggers) {
                    matchingTasks.add(
                        new TaskMinimalInfo(trigger.name(), trigger.description(), "trigger", trigger.componentName()));
                }
            }

            if (includeTaskDispatchers) {
                List<TaskDispatcherMinimalInfo> matchingTaskDispatchers = taskDispatcherTools.searchTaskDispatchers(
                    query);

                taskDispatchersCount = matchingTaskDispatchers.size();

                for (TaskDispatcherMinimalInfo taskDispatcherMinimalInfo : matchingTaskDispatchers) {
                    matchingTasks.add(new TaskMinimalInfo(
                        taskDispatcherMinimalInfo.name(), taskDispatcherMinimalInfo.description(), "taskDispatcher",
                        null));
                }
            }

            matchingTasks =
                AllowedComponentNamesUtils.filter(matchingTasks, TaskMinimalInfo::componentName, toolContext);

            if (normalizedType == null) {
                matchingTasks.sort((task1, task2) -> ToolUtils.compareTasks(task1.name, task1.description,
                    task1.componentName, task2.name, task2.description, task2.componentName, query.toLowerCase()));
            }

            if (effectiveLimit > 0 && matchingTasks.size() > effectiveLimit) {
                matchingTasks = matchingTasks.subList(0, effectiveLimit);
            }

            if (log.isDebugEnabled()) {
                String typeFilter = normalizedType != null ? " (filtered by type: " + normalizedType + ")" : "";
                String limitInfo = " (limited to " + effectiveLimit + ")";

                log.debug(
                    "searchTasks({}, {}, {}): Found {} tasks matching query '{}' after allow-list filter{}{} (pre-filter type breakdown: {} actions, {} triggers, {} taskDispatchers)",
                    query, type, limit, matchingTasks.size(), query, typeFilter, limitInfo, actionsCount,
                    triggersCount, taskDispatchersCount);
            }

            return matchingTasks;
        } catch (RuntimeException exception) {
            logFailure(exception, "searchTasks", query, type, limit);

            throw exception;
        }
    }

    @Tool(
        description = "Validate a task configuration by checking both its structure and properties against the task definition. Returns validation results with any errors found")
    public TaskValidationResult validateTask(
        @ToolParam(description = "The JSON string of the task to validate") String task,
        @ToolParam(
            description = "The type of task: 'action', 'trigger', 'taskDispatcher' or 'clusterElement'") String type,
        @ToolParam(description = "The name of the task for validation") String name,
        @ToolParam(
            description = "For actions/triggers: the component name. Not used for taskDispatchers") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(type, componentName, toolContext, ComponentErrorType.GET_PROPERTIES);

        try {
            StringBuilder errors = new StringBuilder("[");
            StringBuilder warnings = new StringBuilder("[");

            // Create a task definition provider that gets the task properties for validation
            WorkflowValidator.TaskDefinitionProvider taskDefProvider =
                (taskType, kind) -> resolveTaskProperties(type, name, componentName, version, toolContext);

            // Use the refactored WorkflowValidator for single task validation
            WorkflowValidator.validateSingleTask(task, taskDefProvider, errors, warnings);

            String errorMessages = errors.append("]")
                .toString()
                .trim();
            String warningMessages = warnings.append("]")
                .toString()
                .trim();
            boolean isValid = errorMessages.equals("[]");

            if (log.isDebugEnabled()) {
                log.debug(
                    "validateTask({}, {}, {}, {}): Validated task '{}' of type '{}'. Valid: {}, Errors: {}, Warnings: {}",
                    type, name, componentName, version, name, type, isValid, errorMessages, warningMessages);
            }

            return new TaskValidationResult(isValid, errorMessages, warningMessages);

        } catch (RuntimeException exception) {
            logFailure(exception, "validateTask", type, name, componentName, version);

            throw exception;
        }
    }

    private static void logFailure(RuntimeException exception, String toolName, Object... arguments) {
        if (exception instanceof ExecutionException) {
            return;
        }

        String invocation = Arrays.stream(arguments)
            .map(String::valueOf)
            .collect(Collectors.joining(", ", toolName + "(", ")"));

        if (exception instanceof IllegalArgumentException) {
            log.warn("{}: invalid input: {}", invocation, exception.getMessage());
        } else {
            log.error("{}: failed", invocation, exception);
        }
    }

    private List<PropertyInfo> resolveTaskProperties(
        String type, String name, String componentName, Integer version, @Nullable ToolContext toolContext) {

        return switch (StringUtils.trim(type.toLowerCase(Locale.ROOT))) {
            case "action", "trigger", "clusterelement" -> {
                if (componentName == null || StringUtils.isBlank(componentName)) {
                    throw new IllegalArgumentException("componentName is required for " + type + " type");
                }

                yield componentTools.getProperties(componentName, name, version, toolContext);
            }
            case "taskdispatcher" -> taskDispatcherTools.getTaskDispatcherProperties(name, version);
            default -> throw new IllegalArgumentException(INVALID_TASK_TYPE);
        };
    }

    /**
     * Detailed task information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TaskInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the task") String name,
        @JsonProperty("title") @JsonPropertyDescription("The title of the task") String title,
        @JsonProperty("description") @JsonPropertyDescription("The description of the task") String description,
        @JsonProperty("type") @JsonPropertyDescription("The type of the task: action, trigger, or taskDispatcher") String type,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component (null for taskDispatchers)") String componentName,
        @JsonProperty("properties") @JsonPropertyDescription("The properties of the task as JSON string") String properties,
        @JsonProperty("clusterElements") @JsonPropertyDescription("The cluster elements defined in the action. Value contains information on containing multiple elements") Map<String, String> clusterElements,
        @JsonProperty("outputProperties") @JsonPropertyDescription("The output properties of the task as JSON string") String outputProperties) {
    }

    private static void checkAllowedComponent(
        String type, @Nullable String componentName, @Nullable ToolContext toolContext,
        ComponentErrorType componentErrorType) {

        if (StringUtils.equalsIgnoreCase(StringUtils.trim(type), "taskDispatcher")) {
            return;
        }

        if (componentName != null && !AllowedComponentNamesUtils.isAllowed(componentName, toolContext)) {
            throw new ExecutionException(
                AllowedComponentNamesUtils.getNotAllowedMessage(List.of(componentName)), componentErrorType);
        }
    }

    /**
     * Minimal task information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TaskMinimalInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the task") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the task") String description,
        @JsonProperty("type") @JsonPropertyDescription("The type of the task: action, trigger, or taskDispatcher") String type,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component (null for taskDispatchers)") String componentName) {

    }

    /**
     * Task validation result record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TaskValidationResult(
        @JsonProperty("valid") @JsonPropertyDescription("Whether the task is valid") boolean valid,
        @JsonProperty("errors") @JsonPropertyDescription("Error details, which need to be fixed before the task can be valid") String errors,
        @JsonProperty("warnings") @JsonPropertyDescription("Warning details that give additional information") String warnings) {
    }
}
