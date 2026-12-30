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

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.ConnectionSettings;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.InputSettings;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class UpdateProjectDeploymentWorkflowToolCallback implements ToolCallback {

    static final String TOOL_NAME = "updateProjectDeploymentWorkflow";

    private static final Logger log = LoggerFactory.getLogger(UpdateProjectDeploymentWorkflowToolCallback.class);

    private static final String DESCRIPTION = """
        Set the connections and inputs of one workflow in a project deployment, and switch that workflow on or off
        there. Call getProjectDeployment first: it lists the workflowIds and the connections and inputs each one
        needs. A connection must belong to the environment of the deployment. What you leave out keeps its value, so
        pass only what changes. Enabling fails while a required connection or input is missing. A workflow that this
        one calls must have its own connections set first, with another call of this tool; it does not have to be
        switched on. The workflow runs only when the deployment is enabled as well (toggleProjectDeployment); in an
        enabled deployment the change is live at once. Switching a workflow off there stops its running executions,
        so confirm that with the user first. Returns {projectDeploymentId, projectDeploymentEnabled, workflow}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectDeploymentId": {"type": "integer", "description": "Deployment id from listProjectDeployments"},
                "workflowId": {"type": "string", "description": "workflowId from getProjectDeployment"},
                "connections": {
                    "type": "array",
                    "description": "Connections to set, identified by the names getProjectDeployment returned",
                    "items": {
                        "type": "object",
                        "properties": {
                            "workflowNodeName": {"type": "string"},
                            "workflowConnectionKey": {"type": "string"},
                            "connectionId": {"type": "integer", "description": "Id of an existing connection"}
                        },
                        "required": ["workflowNodeName", "workflowConnectionKey", "connectionId"]
                    }
                },
                "inputs": {"type": "object", "description": "Input values to set, by input name"},
                "enabled": {"type": "boolean", "description": "Switch the workflow on or off in this deployment"}
            },
            "required": ["projectDeploymentId", "workflowId"]
        }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateProjectDeploymentWorkflowToolCallback(ProjectDeploymentFacade projectDeploymentFacade) {
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            UpdateProjectDeploymentWorkflowInput input = JsonUtils.read(
                toolInput, UpdateProjectDeploymentWorkflowInput.class);

            Long projectDeploymentId = input.projectDeploymentId();

            if (projectDeploymentId == null) {
                return ToolErrors.toolError("projectDeploymentId is required");
            }

            if (input.workflowId() == null) {
                return ToolErrors.toolError("workflowId is required");
            }

            if (input.connections() == null && input.inputs() == null && input.enabled() == null) {
                return ToolErrors.toolError("Supply at least one of connections, inputs or enabled");
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findWorkspaceError(
                projectDeploymentFacade, toolContext, projectDeploymentId);

            if (workspaceError != null) {
                return ToolErrors.toolError(workspaceError);
            }

            String updateError = updateWorkflow(projectDeploymentId, input);

            if (updateError != null) {
                return ToolErrors.toolError(updateError);
            }

            ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(
                projectDeploymentId);

            return JsonUtils.write(
                new UpdateProjectDeploymentWorkflowOutput(
                    projectDeploymentId, projectDeploymentDTO.enabled(),
                    getSettings(projectDeploymentId, input.workflowId())));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | ConfigurationException exception) {
            return ToolErrors.toolError(exception.getMessage());
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError(
                "You do not have permission to change this deployment, or a connection cannot be used by this " +
                    "workflow in the environment of the deployment");
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                UpdateProjectDeploymentWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }

    private @Nullable String updateWorkflow(long projectDeploymentId, UpdateProjectDeploymentWorkflowInput input) {
        ProjectDeploymentWorkflowSettingsDTO settings = getSettings(projectDeploymentId, input.workflowId());
        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        if (Boolean.TRUE.equals(input.enabled())) {
            Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                projectDeploymentId, projectDeploymentDTO.environment());

            if (approvalLockReasonOptional.isPresent()) {
                return approvalLockReasonOptional.get();
            }
        }

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs =
            projectDeploymentDTO.projectDeploymentWorkflows();

        ProjectDeploymentWorkflowDTO existingWorkflowDTO = projectDeploymentWorkflowDTOs.stream()
            .filter(projectDeploymentWorkflowDTO -> Objects.equals(
                projectDeploymentWorkflowDTO.workflowId(), input.workflowId()))
            .findFirst()
            .orElse(null);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = merge(
            projectDeploymentId, existingWorkflowDTO, input, settings);

        if (projectDeploymentWorkflow.isEnabled()) {
            checkRequiredConnections(settings, projectDeploymentWorkflow.getConnections());
            checkRequiredInputs(settings, projectDeploymentWorkflow.getInputs());
        }

        try {
            projectDeploymentFacade.saveProjectDeploymentWorkflow(projectDeploymentWorkflow);

            return null;
        } catch (AccessDeniedException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn(
                "Unable to change workflow id={} of project deployment id={}", input.workflowId(), projectDeploymentId,
                exception);

            return "Workflow %s of project deployment %s could not be changed: %s".formatted(
                input.workflowId(), projectDeploymentId, EnableFailures.getReason(exception));
        }
    }

    private ProjectDeploymentWorkflowSettingsDTO getSettings(long projectDeploymentId, String workflowId) {
        List<ProjectDeploymentWorkflowSettingsDTO> settings =
            projectDeploymentFacade.getProjectDeploymentWorkflowSettings(projectDeploymentId);

        return settings.stream()
            .filter(curSettings -> Objects.equals(curSettings.workflowId(), workflowId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Project deployment " + projectDeploymentId + " has no workflow " + workflowId +
                    ". Use a workflowId from getProjectDeployment."));
    }

    private static ProjectDeploymentWorkflow merge(
        long projectDeploymentId, @Nullable ProjectDeploymentWorkflowDTO existingWorkflowDTO,
        UpdateProjectDeploymentWorkflowInput input, ProjectDeploymentWorkflowSettingsDTO settings) {

        Map<ConnectionSlot, ProjectDeploymentWorkflowConnection> connections = new LinkedHashMap<>();
        Map<String, Object> inputs = new HashMap<>();

        if (existingWorkflowDTO != null) {
            for (ProjectDeploymentWorkflowConnection connection : existingWorkflowDTO.connections()) {
                connections.put(ConnectionSlot.of(connection), connection);
            }

            inputs.putAll(existingWorkflowDTO.inputs());
        }

        List<ConnectionInput> connectionInputs = input.connections();

        if (connectionInputs != null) {
            for (ConnectionInput connectionInput : connectionInputs) {
                ProjectDeploymentWorkflowConnection connection = toConnection(connectionInput, settings);

                connections.put(ConnectionSlot.of(connection), connection);
            }
        }

        Map<String, Object> newInputs = input.inputs();

        if (newInputs != null) {
            checkInputNames(settings, newInputs);

            inputs.putAll(newInputs);
        }

        boolean enabled = existingWorkflowDTO != null && existingWorkflowDTO.enabled();

        Boolean newEnabled = input.enabled();

        if (newEnabled != null) {
            enabled = newEnabled;
        }

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        if (existingWorkflowDTO != null) {
            projectDeploymentWorkflow.setId(existingWorkflowDTO.id());
            projectDeploymentWorkflow.setVersion(existingWorkflowDTO.version());
        }

        projectDeploymentWorkflow.setConnections(List.copyOf(connections.values()));
        projectDeploymentWorkflow.setEnabled(enabled);
        projectDeploymentWorkflow.setInputs(inputs);
        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        projectDeploymentWorkflow.setWorkflowId(settings.workflowId());

        return projectDeploymentWorkflow;
    }

    private static void checkInputNames(ProjectDeploymentWorkflowSettingsDTO settings, Map<String, Object> newInputs) {
        List<InputSettings> inputSettings = settings.inputs();

        Set<String> inputNames = inputSettings.stream()
            .map(InputSettings::name)
            .collect(Collectors.toSet());

        String unknownInputs = newInputs.keySet()
            .stream()
            .filter(inputName -> !inputNames.contains(inputName))
            .sorted()
            .collect(Collectors.joining(", "));

        if (!unknownInputs.isEmpty()) {
            throw new IllegalArgumentException(
                "Workflow " + settings.workflowId() + " has no input " + unknownInputs +
                    ". Use the names getProjectDeployment returns.");
        }
    }

    private static ProjectDeploymentWorkflowConnection toConnection(
        ConnectionInput connectionInput, ProjectDeploymentWorkflowSettingsDTO settings) {

        ConnectionSlot connectionSlot = new ConnectionSlot(
            connectionInput.workflowNodeName(), connectionInput.workflowConnectionKey());
        List<ConnectionSettings> connectionSettings = settings.connections();

        boolean used = connectionSettings.stream()
            .map(ConnectionSlot::of)
            .anyMatch(connectionSlot::equals);

        if (!used) {
            throw new IllegalArgumentException(
                "Workflow " + settings.workflowId() + " uses no connection " + connectionSlot.describe() +
                    ". Use the names getProjectDeployment returns.");
        }

        Long connectionId = connectionInput.connectionId();

        if (connectionId == null) {
            throw new IllegalArgumentException("connectionId is required for " + connectionSlot.describe());
        }

        return new ProjectDeploymentWorkflowConnection(
            connectionId, connectionSlot.workflowConnectionKey(), connectionSlot.workflowNodeName());
    }

    private static void checkRequiredConnections(
        ProjectDeploymentWorkflowSettingsDTO settings, List<ProjectDeploymentWorkflowConnection> connections) {

        List<ConnectionSlot> connectionSlots = connections.stream()
            .map(ConnectionSlot::of)
            .toList();
        List<ConnectionSettings> connectionSettings = settings.connections();

        String missingConnections = connectionSettings.stream()
            .filter(ConnectionSettings::required)
            .filter(curConnectionSettings -> !connectionSlots.contains(ConnectionSlot.of(curConnectionSettings)))
            .map(curConnectionSettings -> {
                ConnectionSlot connectionSlot = ConnectionSlot.of(curConnectionSettings);

                return connectionSlot.describe() + " (" + curConnectionSettings.componentName() + ")";
            })
            .collect(Collectors.joining(", "));

        if (!missingConnections.isEmpty()) {
            throw new IllegalArgumentException(
                "The workflow cannot be enabled, these connections are missing: " + missingConnections);
        }
    }

    private static void checkRequiredInputs(ProjectDeploymentWorkflowSettingsDTO settings, Map<String, ?> inputs) {
        List<InputSettings> inputSettings = settings.inputs();

        String missingInputs = inputSettings.stream()
            .filter(InputSettings::required)
            .map(InputSettings::name)
            .filter(name -> {
                Object value = inputs.get(name);

                return value == null || (value instanceof String string && string.isBlank());
            })
            .collect(Collectors.joining(", "));

        if (!missingInputs.isEmpty()) {
            throw new IllegalArgumentException(
                "The workflow cannot be enabled, these inputs are missing: " + missingInputs);
        }
    }

    private record ConnectionSlot(@Nullable String workflowNodeName, @Nullable String workflowConnectionKey) {

        private static ConnectionSlot of(ProjectDeploymentWorkflowConnection connection) {
            return new ConnectionSlot(connection.getWorkflowNodeName(), connection.getWorkflowConnectionKey());
        }

        private static ConnectionSlot of(ConnectionSettings connectionSettings) {
            return new ConnectionSlot(
                connectionSettings.workflowNodeName(), connectionSettings.workflowConnectionKey());
        }

        private String describe() {
            return workflowNodeName + "/" + workflowConnectionKey;
        }
    }

    public record ConnectionInput(
        @Nullable String workflowNodeName, @Nullable String workflowConnectionKey, @Nullable Long connectionId) {
    }

    @SuppressFBWarnings("EI")
    public record UpdateProjectDeploymentWorkflowInput(
        @Nullable Long projectDeploymentId, @Nullable String workflowId, @Nullable List<ConnectionInput> connections,
        @Nullable Map<String, Object> inputs, @Nullable Boolean enabled) {
    }

    public record UpdateProjectDeploymentWorkflowOutput(
        long projectDeploymentId, boolean projectDeploymentEnabled, ProjectDeploymentWorkflowSettingsDTO workflow) {
    }
}
