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

package com.bytechef.platform.workflow.tool;

import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.workflow.task.dispatcher.domain.Property;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.exception.TaskDispatcherDefinitionErrorType;
import com.bytechef.platform.workflow.task.dispatcher.facade.TaskDispatcherDefinitionFacade;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Marko Kriskovic
 */
@Component
public class TaskDispatcherTools {

    private static final Logger log = LoggerFactory.getLogger(TaskDispatcherTools.class);

    private static final String FAILED_TO_LIST_TASK_DISPATCHERS = "Failed to list task dispatchers";
    private static final String FAILED_TO_GET_TASK_DISPATCHER = "Failed to get task dispatcher";
    private static final String FAILED_TO_SEARCH_TASK_DISPATCHERS = "Failed to search task dispatchers";

    private final TaskDispatcherDefinitionFacade taskDispatcherDefinitionFacade;

    private static final String DEFAULT_TASK_DISPATCHER_DEFINITION = """
        {
            "label": "Task Dispatcher Task",
            "name": "{taskDispatcherName}_1",
            "type": "{taskDispatcherName}/v{taskDispatcherVersion}",
            "parameters": {}
        }
        """;

    @SuppressFBWarnings("EI")
    public TaskDispatcherTools(TaskDispatcherDefinitionFacade taskDispatcherDefinitionFacade) {
        this.taskDispatcherDefinitionFacade = taskDispatcherDefinitionFacade;
    }

    @Tool(
        description = "List all task dispatchers in the project. Returns a list of task dispatchers with their basic information including name and description")
    public List<TaskDispatcherMinimalInfo> listTaskDispatchers() {
        try {
            List<TaskDispatcherDefinition> taskDispatcherDefinitions =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinitions();

            if (log.isDebugEnabled()) {
                log.debug("listTaskDispatchers(): Found {} task dispatchers", taskDispatcherDefinitions.size());
            }

            return taskDispatcherDefinitions.stream()
                .filter(taskDispatcherDefinition -> !taskDispatcherDefinition.isDeprecated())
                .map(taskDispatcherDefinition -> new TaskDispatcherMinimalInfo(
                    taskDispatcherDefinition.getName(), taskDispatcherDefinition.getDescription(),
                    taskDispatcherDefinition.getVersion()))
                .toList();
        } catch (Exception e) {
            log.error("listTaskDispatchers(): " + FAILED_TO_LIST_TASK_DISPATCHERS, e);

            throw new ExecutionException(
                FAILED_TO_LIST_TASK_DISPATCHERS, e, TaskDispatcherDefinitionErrorType.LIST_TASK_DISPATCHERS);
        }
    }

    @Tool(
        description = "Get comprehensive information about a specific task dispatcher. Returns detailed task dispatcher information including: name, description, and properties")
    public TaskDispatcherInfo getTaskDispatcher(
        @ToolParam(description = "The name of the task dispatcher to retrieve") String name,
        @ToolParam(required = false, description = "The version of the task dispatcher") Integer version) {

        try {
            TaskDispatcherDefinition taskDispatcherDefinition =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinition(name, version);

            if (log.isDebugEnabled()) {
                log.debug("getTaskDispatcher({}, {}): Retrieved task dispatcher {}", name, version, name);
            }

            List<Property> properties = new ArrayList<>(taskDispatcherDefinition.getProperties());

            properties.addAll(taskDispatcherDefinition.getTaskProperties());

            String propertiesJSON = ToolUtils.generateParametersJson(properties);
            String type = taskDispatcherDefinition.getName() + "/v" + taskDispatcherDefinition.getVersion();

            String outputPropertiesJson = null;
            OutputResponse outputResponse =
                taskDispatcherDefinition.isOutputDefined() ? taskDispatcherDefinition.getOutputResponse() : null;

            if (outputResponse != null && outputResponse.outputSchema() != null) {
                outputPropertiesJson = ToolUtils.generateOutputPropertiesJson(outputResponse.outputSchema());
            }

            return new TaskDispatcherInfo(
                taskDispatcherDefinition.getName(), taskDispatcherDefinition.getDescription(),
                taskDispatcherDefinition.getTitle(), type, propertiesJSON, outputPropertiesJson);
        } catch (Exception e) {
            log.error("getTaskDispatcher({}, {}): Failed to get task dispatcher {}", name, version, name, e);

            throw new ExecutionException(
                FAILED_TO_GET_TASK_DISPATCHER, e, TaskDispatcherDefinitionErrorType.GET_TASK_DISPATCHER);
        }
    }

    @Tool(
        description = "Get the output property of a specific task dispatcher. Returns the structure of the output property")
    public PropertyInfo getTaskDispatcherOutput(
        @ToolParam(description = "The name of the task dispatcher to retrieve output properties for") String name,
        @ToolParam(required = false, description = "The version of the task dispatcher") Integer version) {

        try {
            TaskDispatcherDefinition taskDispatcherDefinition =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinition(name, version);

            // fix it
            OutputResponse outputResponse = null;

            if (taskDispatcherDefinition.isOutputDefined()) {
                if (taskDispatcherDefinition.isOutputSchemaDefined()) {
                    outputResponse = taskDispatcherDefinition.getOutputResponse();
                } else if (taskDispatcherDefinition.isOutputFunctionDefined()) {
                    outputResponse = taskDispatcherDefinitionFacade.executeOutput(taskDispatcherDefinition.getName(),
                        taskDispatcherDefinition.getVersion(), Map.of());
                }
            }

            BaseProperty outputSchema = outputResponse == null ? null : outputResponse.outputSchema();

            if (outputSchema == null) {
                return null;
            }

            if (log.isDebugEnabled()) {
                log.debug(
                    "getTaskDispatcherOutput({}, {}): Retrieved output properties for task dispatcher '{}'", name,
                    version, name);
            }

            return ToolUtils.convertToPropertyInfo(outputSchema);
        } catch (Exception e) {
            log.error(
                "getTaskDispatcherOutput({}, {}): Failed to get output properties for task dispatcher '{}'", name,
                version, name, e);

            throw new ExecutionException("Failed to get output properties", e,
                TaskDispatcherDefinitionErrorType.GET_TASK_DISPATCHER_OUTPUT);
        }
    }

    @Tool(
        description = "Get all properties of a specific task dispatcher. Returns a hierarchical list of properties including nested properties")
    public List<PropertyInfo> getTaskDispatcherProperties(
        @ToolParam(description = "The name of the task dispatcher to retrieve properties for") String name,
        @ToolParam(required = false, description = "The version of the task dispatcher") Integer version) {

        try {
            TaskDispatcherDefinition taskDispatcherDefinition =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinition(name, version);

            List<? extends BaseProperty> properties = taskDispatcherDefinition.getProperties();
            List<? extends BaseProperty> taskProperties = taskDispatcherDefinition.getTaskProperties();

            if (log.isDebugEnabled()) {
                log.debug(
                    "getTaskDispatcherProperties({}, {}): Retrieved {} properties for task dispatcher '{}'", name,
                    version, properties.size(), name);
            }

            List<PropertyInfo> propertyInfos =
                new ArrayList<>(ToolUtils.convertToPropertyInfoList(properties));
            propertyInfos.addAll(ToolUtils.convertToPropertyInfoList(taskProperties));

            return propertyInfos;
        } catch (Exception e) {
            log.error(
                "getTaskDispatcherProperties({}, {}): Failed to get properties for task dispatcher '{}'", name, version,
                name, e);

            throw new ExecutionException("Failed to get properties", e,
                TaskDispatcherDefinitionErrorType.GET_TASK_DISPATCHER_PROPERTIES);
        }
    }

    @Tool(
        description = "Full-text search across task dispatchers. Returns a list of task dispatchers matching the search query in name or description.")
    public List<TaskDispatcherMinimalInfo> searchTaskDispatchers(
        @ToolParam(
            description = "The search query to match against task dispatcher names and descriptions") String query) {

        try {
            List<TaskDispatcherDefinition> taskDispatcherDefinitions =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinitions();
            String lowerQuery = query.toLowerCase()
                .trim();

            List<TaskDispatcherMinimalInfo> matchingTaskDispatchers = taskDispatcherDefinitions.stream()
                .filter(taskDispatcherDefinition -> !taskDispatcherDefinition.isDeprecated())
                .filter(taskDispatcherDefinition -> ToolUtils.matchesQuery(
                    taskDispatcherDefinition.getName(), taskDispatcherDefinition.getDescription(), null, null,
                    lowerQuery))
                .map(taskDispatcherDefinition -> new TaskDispatcherMinimalInfo(
                    taskDispatcherDefinition.getName(), taskDispatcherDefinition.getDescription(),
                    taskDispatcherDefinition.getVersion()))
                .sorted((td1, td2) -> ToolUtils.compareTasks(
                    td1.name(), td1.description(), null, td2.name(), td2.description(), null, lowerQuery))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchTaskDispatchers({}): Found {} task dispatchers matching query '{}'", query,
                    matchingTaskDispatchers.size(), query);
            }

            return matchingTaskDispatchers;
        } catch (Exception e) {
            log.error(
                "searchTaskDispatchers({}): Failed to search task dispatchers with query '{}'", query, query, e);

            throw new ExecutionException(
                FAILED_TO_SEARCH_TASK_DISPATCHERS, e, TaskDispatcherDefinitionErrorType.SEARCH_TASK_DISPATCHERS);
        }
    }

    @Tool(
        description = "Get the task dispatcher definition template for a specific task dispatcher. Returns a structured JSON with template and conditional parameters")
    public String getTaskDispatcherDefinition(
        @ToolParam(description = "The name of the task dispatcher to generate definition for") String name,
        @ToolParam(required = false, description = "The version of the task dispatcher") Integer version) {

        try {
            TaskDispatcherDefinition taskDispatcherDefinition =
                taskDispatcherDefinitionFacade.getTaskDispatcherDefinition(name, version);

            List<Property> properties = new ArrayList<>(taskDispatcherDefinition.getProperties());

            properties.addAll(taskDispatcherDefinition.getTaskProperties());

            // Extract properties for the task dispatche definition
            String parametersJson = ToolUtils.generateParametersJson(properties);

            // Generate the task dispatche definition using the template with actual parameters
            String taskDispatcherDefinitionString = DEFAULT_TASK_DISPATCHER_DEFINITION
                .replace("{taskDispatcherName}", name)
                .replace("{taskDispatcherVersion}", String.valueOf(taskDispatcherDefinition.getVersion()))
                .replace("\"parameters\": {}", "\"parameters\": " + parametersJson);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getTaskDispatcherDefinition({}, {}): Generated task dispatcher definition for {}", name, version,
                    name);
            }

            return taskDispatcherDefinitionString;
        } catch (Exception e) {
            log.error(
                "getTaskDispatcherDefinition({}, {}): Failed to generate task dispatcher definition for '{}'", name,
                version, name, e);

            throw new ExecutionException(
                "Failed to generate task dispatcher definition", e,
                TaskDispatcherDefinitionErrorType.GET_TASK_DISPATCHER_DEFINITION);
        }
    }

    public String getTaskDispatcherInstructions(String taskDispatcher) {
        return switch (taskDispatcher) {
            case "branch" ->
                """
                    'expression' is the raw expression that will be evaluated.
                    Example:
                    "expression": "${taskName.numberProperty} >= 7 && !contains({'EMPTY','REGEX'}, ${taskName.stringProperty}) || ${taskName.booleanProperty} != false"

                    The result of the evaluation will get compared to cases[i].key. If no match is found, the default case will be used.
                    """;
            case "condition" ->
                """
                    If 'rawExpression' is true, then fill out 'expression' with Spring Expression Language (SpEL), if false fill out 'conditions'.
                    'expression' is the raw expression that will be evaluated.
                    Example:
                    "expression": "${taskName.numberProperty} >= 7 && !contains({'EMPTY','REGEX'}, ${taskName.stringProperty}) || ${taskName.booleanProperty} != false"

                    'conditions' have 2 nested arrays:
                    - the first array is for OR conditions
                    - the second array is for AND conditions
                    Example:
                    "conditions": [
                      [
                        {
                          "type": "number",
                          "value1": "${taskName.numberProperty}",
                          "operation": "GREATER_EQUALS",
                          "value2": "7"
                        },
                        {
                          "type": "string",
                          "value1": "${taskName.stringProperty}",
                          "operation": "NOT_CONTAINS",
                          "value2": "EMPTY"
                        },
                        {
                          "type": "string",
                          "value1": "${taskName.stringProperty}",
                          "operation": "NOT_CONTAINS",
                          "value2": "REGEX"
                        }
                      ],
                      [
                        {
                          "type": "boolean",
                          "value1": "${taskName.booleanProperty}",
                          "operation": "NOT_EQUALS",
                          "value2": "false"
                        }
                      ]
                    ]

                    There are 2 arrays with 'task' type:
                    - 'caseTrue' - tasks when the conditions evaluate to true
                    - 'caseFalse' - tasks when the conditions evaluate to false
                    """;
            case "callAiAgent" ->
                """
                    'agentUuid' is the uuid of the agent to call, as listAiAgents returns it. Never use the agent's id or name, and never invent a uuid. If you cannot get the uuid, leave it empty and say that the user must select the agent.
                    'message' is the message sent to the agent.
                    'conversationId' is optional. Leave it out to start a new conversation on every call. Set it only when several calls must share one memory.
                    The agent's answer is ${taskName.message}.
                    Use this task to call an existing AI Agent of the workspace. To build a new agent inside the workflow, use the AI Agent component instead.
                    The agent must be published before a deployed workflow can call it. An agent in the same project is published together with the workflow.
                    """;
            case "each" ->
                """
                    'items' is an array that contains the items to iterate over. All items are processed in parallel, without a guaranteed order. Use 'loop' when the order matters.
                    'iteratee' is ONE task object, not an array. When each item needs several tasks, use 'loop', or put a 'subflow' task there.
                    Inside iteratee, the current item is ${taskName.item} and its position is ${taskName.index}.
                    Example:
                    "iteratee": { "name": "httpClient_1", "type": "httpClient/v1/get", "parameters": { "uri": "${each_1.item.url}" } }
                    """;
            case "fork-join" ->
                """
                    'branches' is an array of branches, and every branch is an array of tasks. The branches run in parallel, the tasks inside one branch run in order.
                    A task can only use outputs of earlier tasks in its own branch, never of another branch.
                    After the fork-join, the output of the last task of each branch is ${taskName.branch_0}, ${taskName.branch_1} and so on.
                    Example:
                    "branches": [ [ {task}, {task} ], [ {task} ] ]
                    """;
            case "graph" ->
                """
                    Use a graph only when tasks must jump back or be reached from several places. For simple choices use 'condition' or 'branch'.
                    'nodes' is an array of tasks. The name of a task is its node name.
                    'transitions' connect the nodes. 'from' and 'to' are node names.
                    'condition' is a formula that starts with '=', for example "=counter < 2". A transition without a condition is the default one. Each node can have only one default transition.
                    'startNode' is the name of the first node. When it is empty, the first node in 'nodes' starts.
                    A node without a matching transition ends the graph. Every cycle needs a condition that ends it.
                    """;
            case "loopBreak" ->
                """
                    Stops the surrounding loop. It has no parameters and is only valid inside the 'iteratee' of a 'loop' task, usually in a branch of a 'condition' task.
                    """;
            case "on-error" ->
                """
                    There are 2 arrays with 'task' type:
                    - 'main-branch' - tasks to run
                    - 'on-error-branch' - tasks to run when a task in 'main-branch' fails
                    Inside 'on-error-branch' the error is ${taskName.error.message} and ${taskName.error.stackTrace}.
                    """;
            case "parallel" ->
                """
                    'tasks' is an array of tasks that all start at the same time. None of them can use the output of another one.
                    Use 'fork-join' when tasks must run in order inside a parallel branch.
                    """;
            case "subflow" ->
                """
                    'workflowUuid' is the workflow_uuid of the workflow to call, as the workflow tools return it. Never use the workflow id, and never invent a uuid. If you cannot get the uuid, leave it empty and say that the user must select the workflow.
                    The called workflow must start with the "workflow/v1/newWorkflowCall" trigger.
                    'inputs' is an object with the inputs that the inputSchema of that trigger defines.
                    The output of the called workflow is the output of this task.
                    """;
            case "terminate" ->
                """
                    Stops the whole workflow run. 'message' is the reason. Put it in a branch of a 'condition' or 'branch' task, because no task after it runs.
                    """;
            case "loop", "map" ->
                """
                    'items' is an array that contains the items to loop over.
                    'iteratee' is an array that contains the tasks to execute for each item.
                    There is a secret output parameter that can only be used inside iteratee and it represents the item
                    Example:
                    ${taskName.item}
                    ${taskName.item.stringParameter}
                    ${taskName.item[0].numberParameter}
                    """;
            default -> null;
        };
    }

    /**
     * Comprehensive task dispatcher information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TaskDispatcherInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the task dispatcher") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the task dispatcher") String description,
        @JsonProperty("title") @JsonPropertyDescription("The title of the task dispatcher") String title,
        @JsonProperty("type") @JsonPropertyDescription("The type of the task dispatcher in format {name}/v{version}") String type,
        @JsonProperty("properties") @JsonPropertyDescription("The properties of the task dispatcher as JSON string") String properties,
        @JsonProperty("outputProperties") @JsonPropertyDescription("The output properties of the task dispatcher as JSON string") String outputProperties) {
    }

    /**
     * Minimal task dispatcher information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TaskDispatcherMinimalInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the task dispatcher") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the task dispatcher") String description,
        @JsonProperty("version") @JsonPropertyDescription("The version of the task dispatcher") int version) {
    }
}
