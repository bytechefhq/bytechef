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

package com.bytechef.automation.ai.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.DelegateToolErrors;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
public class WorkspaceScopedSubAgentToolCallback implements ToolCallback {

    public static final String APP_CALLABLE_KEY = "bytechef.workflowEditor.appCallable";

    private static final Logger log = LoggerFactory.getLogger(WorkspaceScopedSubAgentToolCallback.class);

    private static final JsonMapper SCHEMA_MAPPER = JsonMapper.builder()
        .build();
    private static final TypeReference<Map<String, Object>> SCHEMA_TYPE = new TypeReference<>() {};

    private static final String ENVIRONMENT = "environment";
    private static final String KIND = "kind";
    private static final String PERSISTED_WORKFLOW_CAPTURE_KEY = "bytechef.workflowEditor.persistedWorkflows";
    private static final String REQUEST = "request";
    private static final String WORKSPACE_ID = "workspaceId";

    private static final Map<String, Object> ENVIRONMENT_PROPERTY = Map.of(
        "type", "string",
        "description",
        "Target environment: DEVELOPMENT, STAGING, or PRODUCTION. Required unless the API key or the chat already "
            + "fixes it; ask the user which one to use, never guess.");

    private static final Map<String, Object> WORKSPACE_ID_PROPERTY = Map.of(
        "type", "integer",
        "description",
        "Target workspace id. Optional inside a Copilot chat, which defaults to the chat's workspace; otherwise required - call listWorkspaces to find it.");

    private static final String API_ENDPOINT_INSTRUCTION =
        "\n\nAPI endpoint requirements: the workflow's trigger is apiPlatform/v1/newApiRequest. Its required " +
            "request parameter is an object whose headers, parameters and body entries are each a string holding a " +
            "JSON Schema of that part of the request (an empty object when the request carries nothing); its " +
            "response parameter is an object whose success, invalidInput, internalError and forbidden entries are " +
            "each a string holding a JSON Schema of that response case. The workflow's last task is " +
            "apiPlatform/v1/responseToAPIRequest with a responseType parameter naming the response case it sends: " +
            "SUCCESS, INVALID_INPUT, INTERNAL_ERROR or FORBIDDEN, and a response parameter, an object whose entry " +
            "for that case (success, invalidInput, internalError or forbidden) holds the value sent back as the JSON " +
            "body, matching that case's schema. Edit only workflows of the project's DRAFT version.";

    private static final String APP_CALLABLE_INSTRUCTION =
        "\n\nApp-callable requirements: the workflow's trigger is workflow/v1/newWorkflowCall with an inputSchema " +
            "parameter that is a string holding a JSON Schema that describes every value the caller supplies. The " +
            "workflow ends with a workflow/v1/responseToWorkflowCall task carrying an outputSchema parameter that " +
            "is a string holding a JSON Schema of the result. Edit only workflows of the project's DRAFT version.";

    private static final String SCHEDULED_INSTRUCTION =
        "\n\nScheduled requirements: the workflow's trigger is one of schedule/v1/cron, schedule/v1/everyDay, " +
            "schedule/v1/everyWeek, schedule/v1/everyMonth or schedule/v1/interval. The workflow writes its results " +
            "with a dataTable/v1/createRecords or dataTable/v1/updateRecord task whose table parameter is the data " +
            "table's baseName. Edit only workflows of the project's DRAFT version.";

    private final ToolCallback delegate;
    private final boolean deployProjectRegistered;
    private final Map<WorkflowKind, WorkflowKindChecker> workflowKindCheckers;
    private final WorkspaceFacade workspaceFacade;

    public WorkspaceScopedSubAgentToolCallback(ToolCallback delegate, WorkspaceFacade workspaceFacade) {
        this(delegate, workspaceFacade, List.of());
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WorkspaceScopedSubAgentToolCallback(
        ToolCallback delegate, WorkspaceFacade workspaceFacade, List<WorkflowKindChecker> workflowKindCheckers) {

        this.delegate = delegate;
        this.workflowKindCheckers = toWorkflowKindCheckerMap(workflowKindCheckers);
        this.deployProjectRegistered = this.workflowKindCheckers.containsKey(WorkflowKind.APP_CALLABLE);
        this.workspaceFacade = workspaceFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        ToolDefinition delegateToolDefinition = delegate.getToolDefinition();

        String description = delegateToolDefinition.description() +
            " Supply workspaceId outside a Copilot chat (call listWorkspaces to find it). Supply environment" +
            " (DEVELOPMENT, STAGING, or PRODUCTION) to target another environment.";

        if (!workflowKindCheckers.isEmpty()) {
            description += " Set kind to build a workflow of that kind.";
        }

        return ToolDefinition.builder()
            .name(delegateToolDefinition.name())
            .description(description)
            .inputSchema(SCHEMA_MAPPER.writeValueAsString(getInputSchema(delegateToolDefinition.inputSchema())))
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            Map<String, Object> delegateInput = new LinkedHashMap<>(JsonUtils.readMap(toolInput));

            Object workspaceIdValue = delegateInput.remove(WORKSPACE_ID);
            Object environmentValue = delegateInput.remove(ENVIRONMENT);
            Object kindValue = workflowKindCheckers.isEmpty() ? null : delegateInput.remove(KIND);

            if (isRequestRequired() && isBlank(delegateInput.get(REQUEST))) {
                return ToolErrors.toolError("request is required and must not be blank");
            }

            WorkflowKindChecker workflowKindChecker = null;

            if (kindValue != null) {
                workflowKindChecker = fetchWorkflowKindChecker(kindValue.toString());

                if (workflowKindChecker == null) {
                    return ToolErrors.toolError(
                        "Unknown kind '" + kindValue + "'. Supported: " + getSupportedKinds());
                }
            }

            Long requestedWorkspaceId = null;

            if (workspaceIdValue != null) {
                requestedWorkspaceId = toWorkspaceId(workspaceIdValue);

                if (requestedWorkspaceId == null) {
                    return ToolErrors.toolError("Invalid tool input: workspaceId must be an integer");
                }
            }

            Long workspaceId;

            try {
                workspaceId = AutomationToolInvocationContext.resolveWorkspaceId(
                    requestedWorkspaceId, toolContext, workspaceFacade);
            } catch (WorkspaceNotAccessibleException exception) {
                return ToolErrors.toolError(exception.getMessage());
            }

            if (workspaceId == null) {
                return ToolErrors.toolError("workspaceId is required - call listWorkspaces to find the workspace id.");
            }

            long environmentId;

            try {
                environmentId = AutomationToolInvocationContext.resolveEnvironmentId(
                    environmentValue == null ? null : environmentValue.toString(), toolContext);
            } catch (UnknownEnvironmentException exception) {
                return ToolErrors.toolError(exception.getMessage());
            }

            Map<String, Object> forwardedContext = AutomationToolInvocationContext.toForwardedContext(
                toolContext, workspaceId, environmentId);

            if (workflowKindChecker == null) {
                return AutomationToolInvocationContext.callInEnvironment(
                    environmentId,
                    () -> delegate.call(JsonUtils.write(delegateInput), new ToolContext(forwardedContext)));
            }

            Map<String, Object> kindForwardedContext = withCaptureHolder(forwardedContext);

            kindForwardedContext.put(APP_CALLABLE_KEY, true);

            Object request = delegateInput.get(REQUEST);

            delegateInput.put(
                REQUEST, (request == null ? "" : request.toString()) + getInstruction(workflowKindChecker.kind()));

            String result = AutomationToolInvocationContext.callInEnvironment(
                environmentId,
                () -> delegate.call(JsonUtils.write(delegateInput), new ToolContext(kindForwardedContext)));

            return checkKind(result, getCapturedWorkflowIds(kindForwardedContext), workflowKindChecker);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            ToolDefinition toolDefinition = delegate.getToolDefinition();

            return DelegateToolErrors.toToolError(
                WorkspaceScopedSubAgentToolCallback.class, toolDefinition.name(), exception);
        }
    }

    private String checkKind(String result, List<String> workflowIds, WorkflowKindChecker workflowKindChecker) {
        if (workflowIds.isEmpty()) {
            return result;
        }

        WorkflowKind workflowKind = workflowKindChecker.kind();
        List<String> failures = new ArrayList<>();

        for (String workflowId : workflowIds) {
            CallableWorkflowCheck callableWorkflowCheck;

            try {
                callableWorkflowCheck = workflowKindChecker.check(workflowId);
            } catch (RuntimeException exception) {
                log.warn("Checking whether workflow {} is of kind {} failed", workflowId, workflowKind, exception);

                failures.add("workflowId " + workflowId + ": could not be checked");

                continue;
            }

            if (!callableWorkflowCheck.callable()) {
                failures.add("workflowId " + workflowId + ": " + String.join("; ", callableWorkflowCheck.problems()));
            }
        }

        if (!failures.isEmpty()) {
            return ToolErrors.toolError(
                getFailurePrefix(workflowKind) + " " + String.join(" | ", failures) +
                    ". Call buildWorkflow again with kind " + workflowKind + ", naming the workflowId, to fix it.");
        }

        return switch (workflowKind) {
            case APP_CALLABLE -> result + "\n\nApp-callable: " + String.join(", ", workflowIds) +
                ". Publish the project, then call deployProject.";
            case API_ENDPOINT -> result + "\n\n" + describeApiEndpointWorkflows(workflowIds, workflowKindChecker);
            case SCHEDULED -> result + "\n\n" + describeScheduledWorkflows(workflowIds, workflowKindChecker);
        };
    }

    private static String describeApiEndpointWorkflows(
        List<String> workflowIds, WorkflowKindChecker workflowKindChecker) {

        Map<String, String> workflowUuids = fetchWorkflowUuids(workflowIds, workflowKindChecker);

        return (workflowIds.size() == 1 ? "API endpoint workflow: " : "API endpoint workflows: ") +
            describeWorkflows(workflowIds, workflowUuids) +
            ". Publish the project, then createAppApiCollection / createAppApiEndpoint.";
    }

    private String describeScheduledWorkflows(List<String> workflowIds, WorkflowKindChecker workflowKindChecker) {
        Map<String, String> workflowUuids = fetchWorkflowUuids(workflowIds, workflowKindChecker);

        String nextStep;

        if (!deployProjectRegistered) {
            nextStep = "deploy it in the ByteChef UI with " +
                (workflowIds.size() == 1 ? "this workflow enabled." : "these workflows enabled.");
        } else if (workflowUuids.isEmpty()) {
            nextStep = "call deployProject with " +
                (workflowIds.size() == 1 ? "the workflow enabled." : "the workflows enabled.");
        } else {
            nextStep = "call deployProject with " +
                (workflowUuids.size() == 1 ? "this workflow uuid" : "these workflow uuids") + " in enabledWorkflows.";
        }

        return (workflowIds.size() == 1 ? "Scheduled workflow: " : "Scheduled workflows: ") +
            describeWorkflows(workflowIds, workflowUuids) + ". Publish the project, then " + nextStep;
    }

    private static String describeWorkflows(List<String> workflowIds, Map<String, String> workflowUuids) {
        return workflowIds.stream()
            .map(workflowId -> workflowUuids.containsKey(workflowId)
                ? workflowId + " (uuid " + workflowUuids.get(workflowId) + ")" : workflowId)
            .collect(Collectors.joining(", "));
    }

    private static Map<String, String> fetchWorkflowUuids(
        List<String> workflowIds, WorkflowKindChecker workflowKindChecker) {

        Map<String, String> workflowUuids = new LinkedHashMap<>();

        for (String workflowId : workflowIds) {
            try {
                workflowKindChecker.fetchWorkflowUuid(workflowId)
                    .ifPresent(workflowUuid -> workflowUuids.put(workflowId, workflowUuid));
            } catch (RuntimeException exception) {
                log.warn("Fetching the uuid of workflow {} failed", workflowId, exception);
            }
        }

        return workflowUuids;
    }

    private static List<String> getCapturedWorkflowIds(Map<String, Object> context) {
        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?> captures)) {
            return List.of();
        }

        Set<String> workflowIds = new LinkedHashSet<>();

        synchronized (captures) {
            for (Object capture : captures) {
                if (capture instanceof Map<?, ?> entry && entry.get("workflowId") instanceof String workflowId) {
                    workflowIds.add(workflowId);
                }
            }
        }

        return List.copyOf(workflowIds);
    }

    private static String getFailurePrefix(WorkflowKind workflowKind) {
        return switch (workflowKind) {
            case APP_CALLABLE -> "The workflow was saved but an app cannot call it.";
            case API_ENDPOINT -> "The workflow was saved but it is not an API endpoint workflow.";
            case SCHEDULED -> "The workflow was saved but it is not a scheduled workflow.";
        };
    }

    private static String getInstruction(WorkflowKind workflowKind) {
        return switch (workflowKind) {
            case APP_CALLABLE -> APP_CALLABLE_INSTRUCTION;
            case API_ENDPOINT -> API_ENDPOINT_INSTRUCTION;
            case SCHEDULED -> SCHEDULED_INSTRUCTION;
        };
    }

    private static String getKindDescription(WorkflowKind workflowKind) {
        return switch (workflowKind) {
            case APP_CALLABLE -> "APP_CALLABLE: an app calls it (workflow/v1/newWorkflowCall trigger, closing " +
                "workflow/v1/responseToWorkflowCall task).";
            case API_ENDPOINT -> "API_ENDPOINT: it serves an API Platform endpoint (apiPlatform/v1/newApiRequest " +
                "trigger, closing apiPlatform/v1/responseToAPIRequest task).";
            case SCHEDULED -> "SCHEDULED: it runs on a schedule trigger and writes its results to a data table.";
        };
    }

    private static Map<WorkflowKind, WorkflowKindChecker> toWorkflowKindCheckerMap(
        List<WorkflowKindChecker> workflowKindCheckers) {

        Map<WorkflowKind, WorkflowKindChecker> workflowKindCheckerMap = new EnumMap<>(WorkflowKind.class);

        for (WorkflowKindChecker workflowKindChecker : workflowKindCheckers) {
            WorkflowKindChecker existingWorkflowKindChecker = workflowKindCheckerMap.putIfAbsent(
                workflowKindChecker.kind(), workflowKindChecker);

            if (existingWorkflowKindChecker != null) {
                log.warn(
                    "Workflow kind {} is claimed by both {} and {}; using {}", workflowKindChecker.kind(),
                    existingWorkflowKindChecker.getClass()
                        .getName(),
                    workflowKindChecker.getClass()
                        .getName(),
                    existingWorkflowKindChecker.getClass()
                        .getName());
            }
        }

        return Collections.unmodifiableMap(workflowKindCheckerMap);
    }

    private @Nullable WorkflowKindChecker fetchWorkflowKindChecker(String kind) {
        for (Map.Entry<WorkflowKind, WorkflowKindChecker> entry : workflowKindCheckers.entrySet()) {
            WorkflowKind workflowKind = entry.getKey();

            if (workflowKind.name()
                .equalsIgnoreCase(kind.trim())) {

                return entry.getValue();
            }
        }

        return null;
    }

    private Map<String, Object> getKindProperty() {
        List<String> kinds = workflowKindCheckers.keySet()
            .stream()
            .map(WorkflowKind::name)
            .toList();

        String description = "The kind of workflow to build; the specialist gets that kind's requirements. " +
            workflowKindCheckers.keySet()
                .stream()
                .map(WorkspaceScopedSubAgentToolCallback::getKindDescription)
                .collect(Collectors.joining(" "))
            +
            " Only DRAFT workflows are edited, and the result says whether every saved workflow fits the kind." +
            " Omit it for any other workflow.";

        Map<String, Object> kindProperty = new LinkedHashMap<>();

        kindProperty.put("type", "string");
        kindProperty.put("enum", kinds);
        kindProperty.put("description", description);

        return kindProperty;
    }

    private String getSupportedKinds() {
        return workflowKindCheckers.keySet()
            .stream()
            .map(WorkflowKind::name)
            .collect(Collectors.joining(", "));
    }

    private boolean isRequestRequired() {
        ToolDefinition delegateToolDefinition = delegate.getToolDefinition();

        Map<String, Object> delegateInputSchema = SCHEMA_MAPPER.readValue(
            delegateToolDefinition.inputSchema(), SCHEMA_TYPE);

        Object required = delegateInputSchema.get("required");

        return required instanceof List<?> requiredNames && requiredNames.contains(REQUEST);
    }

    private Map<String, Object> getInputSchema(String delegateInputSchema) {
        Map<String, Object> inputSchema =
            new LinkedHashMap<>(SCHEMA_MAPPER.readValue(delegateInputSchema, SCHEMA_TYPE));

        Map<String, Object> properties = new LinkedHashMap<>();

        if (inputSchema.get("properties") instanceof Map<?, ?> delegateProperties) {
            delegateProperties.forEach((name, property) -> properties.put(String.valueOf(name), property));
        }

        properties.put(WORKSPACE_ID, WORKSPACE_ID_PROPERTY);
        properties.put(ENVIRONMENT, ENVIRONMENT_PROPERTY);

        if (!workflowKindCheckers.isEmpty()) {
            properties.put(KIND, getKindProperty());
        }

        inputSchema.put("type", "object");
        inputSchema.put("properties", properties);

        return inputSchema;
    }

    private static Map<String, Object> withCaptureHolder(Map<String, Object> forwardedContext) {
        Map<String, Object> context = new HashMap<>(forwardedContext);

        context.putIfAbsent(
            PERSISTED_WORKFLOW_CAPTURE_KEY, Collections.synchronizedList(new ArrayList<Map<String, Object>>()));

        return context;
    }

    private static @Nullable Long toWorkspaceId(Object workspaceIdValue) {
        BigDecimal workspaceIdNumber;

        try {
            workspaceIdNumber = new BigDecimal(workspaceIdValue.toString()
                .strip());
        } catch (NumberFormatException exception) {
            return null;
        }

        try {
            return workspaceIdNumber.longValueExact();
        } catch (ArithmeticException exception) {
            return null;
        }
    }

    private static boolean isBlank(@Nullable Object value) {
        return value == null || value.toString()
            .isBlank();
    }
}
