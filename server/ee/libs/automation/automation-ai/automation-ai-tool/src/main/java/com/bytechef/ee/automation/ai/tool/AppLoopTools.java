/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.tool;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.DeployedConnection;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.MissingInput;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.RemovedWorkflow;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.UnresolvedConnection;
import com.bytechef.automation.configuration.dto.DeploymentConnectionChoiceDTO;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.dto.AppCallableWorkflowDTO;
import com.bytechef.ee.automation.app.dto.AppWorkspaceConnectionDTO;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowFacade;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;

/**
 * The management MCP tools of the Apps agent loop: deploy a project for an app, list the connections to choose from,
 * list what an app can call. DEVELOPMENT only; the workspace comes from {@code WorkspaceScopedFlatToolCallback}. They
 * run as the MCP key's user and go through facades only. Refusals are returned as values, never thrown: the wrapper
 * reduces a thrown exception to its class name, and the agent needs the message to correct itself.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppLoopTools {

    private static final Logger log = LoggerFactory.getLogger(AppLoopTools.class);

    static final String ACCEPT_AND_FILL_NEEDS =
        "a person accepts the app's needs and fills them for its preview, in ByteChef or with 'bytechef automation " +
            "app needs set --accept' and 'bytechef automation app preview set'";
    static final String DEVELOPMENT_ONLY = "The app loop runs in DEVELOPMENT only";
    static final String STATUS_ARMING_FAILED = "arming failed";
    static final String STATUS_DEPLOYED = "deployed";
    static final String STATUS_REFUSED = "refused";
    static final String STATUS_UNRESOLVED = "unresolved";

    private static final String DEPLOY_PROJECT_PERMISSIONS =
        "WORKFLOW_EDIT on the project in DEVELOPMENT, DEPLOYMENT_VIEW in DEVELOPMENT, DEPLOYMENT_EDIT on the " +
            "project's DEVELOPMENT deployment, CONNECTION_VIEW in DEVELOPMENT";
    private static final String UNRESOLVED_MESSAGE =
        "Nothing was written. Pass connections (one {workflowUuid, workflowNodeName, key, connectionId} per " +
            "unresolved slot, chosen from its candidates) and inputs for the missing ones, then call deployProject " +
            "again.";

    private final AppAgentFacade appAgentFacade;
    private final AppFacade appFacade;
    private final AppWorkflowFacade appWorkflowFacade;
    private final CallableWorkflowChecker callableWorkflowChecker;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;

    @SuppressFBWarnings("EI")
    public AppLoopTools(
        AppAgentFacade appAgentFacade, AppFacade appFacade, AppWorkflowFacade appWorkflowFacade,
        CallableWorkflowChecker callableWorkflowChecker, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectFacade projectFacade, ProjectWorkflowFacade projectWorkflowFacade) {

        this.appAgentFacade = appAgentFacade;
        this.appFacade = appFacade;
        this.appWorkflowFacade = appWorkflowFacade;
        this.callableWorkflowChecker = callableWorkflowChecker;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
    }

    @Tool(
        description = "Deploy a project's latest published version to its single DEVELOPMENT deployment (created " +
            "the first time, updated in place after that, so confirmed app needs stay valid) and enable it. Every workflow "
            +
            "of the version gets a deployment row: enabledWorkflows (workflow uuids) are enabled, the others keep " +
            "their state, and when enabledWorkflows is omitted the app-callable workflows are enabled. A connection " +
            "slot gets the only usable connection that fits; otherwise pass connections " +
            "[{workflowUuid, workflowNodeName, key, connectionId}] from the candidates the result lists. inputs " +
            "maps a workflow uuid to its deployment inputs. Call publishProject first. An app calls an enabled " +
            "app-callable workflow once " + ACCEPT_AND_FILL_NEEDS + ". Every workflow " +
            "carries draftWorkflowId, the id of its new DRAFT. For a visual workflow the next " +
            "change goes to that DRAFT (updateWorkflow, or, in an app repository, the workflow file applied with " +
            "the bytechef CLI); a code project changes only through its source (updateCodeWorkflowSource, or its " +
            "file deployed again), never a workflow tool, even though it lists draftWorkflowId too.")
    public DeployProjectResult deployProject(
        @ToolParam(description = "The id of the project to deploy") long projectId,
        @ToolParam(
            required = false,
            description = "The DEVELOPMENT deployment to update; needed only when the project has several") @Nullable Long projectDeploymentId,
        @ToolParam(
            required = false,
            description = "Workflow uuids to enable; omitted, the app-callable workflows are enabled") @Nullable List<String> enabledWorkflows,
        @ToolParam(
            required = false,
            description = "An explicit connection per slot: workflowUuid, workflowNodeName, key, connectionId") @Nullable List<ConnectionChoice> connections,
        @ToolParam(
            required = false,
            description = "Deployment inputs per workflow uuid") @Nullable Map<String, Map<String, Object>> inputs,
        ToolContext toolContext) {

        ToolScope toolScope = ToolScope.of(toolContext);

        if (toolScope.refusal() != null) {
            return DeployProjectResult.refused(toolScope.refusal(), List.of());
        }

        String inputProblem = getInputProblem(enabledWorkflows, connections, inputs);

        if (inputProblem != null) {
            return DeployProjectResult.refused(inputProblem, List.of());
        }

        long workspaceId = toolScope.workspaceId();

        DeployProjectResultDTO deployProjectResultDTO;

        try {
            ProjectDTO project = fetchProject(projectId);

            if (project == null) {
                return DeployProjectResult.refused("Project %d does not exist".formatted(projectId), List.of());
            }

            if (!Objects.equals(project.workspaceId(), workspaceId)) {
                return DeployProjectResult.refused(
                    "Project %d does not belong to workspace %d".formatted(projectId, workspaceId), List.of());
            }

            Optional<ProjectVersion> lastPublishedProjectVersionOptional = fetchLastPublishedProjectVersion(project);

            if (lastPublishedProjectVersionOptional.isPresent()) {
                ProjectVersion lastPublishedProjectVersion = lastPublishedProjectVersionOptional.get();

                Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                    projectId, Environment.DEVELOPMENT, lastPublishedProjectVersion.getVersion());

                if (approvalLockReasonOptional.isPresent()) {
                    return DeployProjectResult.refused(approvalLockReasonOptional.get(), List.of());
                }
            }

            Long targetProjectDeploymentId = projectDeploymentId;

            if (targetProjectDeploymentId == null) {
                List<DeploymentChoice> deployments = getDevelopmentDeployments(workspaceId, projectId);

                if (deployments.size() > 1) {
                    return DeployProjectResult.refused(
                        "Project %d has several DEVELOPMENT deployments; pass projectDeploymentId".formatted(
                            projectId),
                        deployments);
                }

                if (deployments.size() == 1) {
                    DeploymentChoice deploymentChoice = deployments.getFirst();

                    targetProjectDeploymentId = deploymentChoice.projectDeploymentId();
                }
            }

            deployProjectResultDTO = projectDeploymentFacade.deployProject(
                projectId, targetProjectDeploymentId,
                enabledWorkflows == null ? getAppCallableWorkflowUuids(project) : enabledWorkflows,
                toConnectionChoiceDTOs(connections), toInputs(inputs));
        } catch (AccessDeniedException accessDeniedException) {
            return DeployProjectResult.refused(
                getAccessDeniedMessage(accessDeniedException, DEPLOY_PROJECT_PERMISSIONS), List.of());
        } catch (NoSuchElementException noSuchElementException) {
            log.warn("Deploying project {} failed on a missing element", projectId, noSuchElementException);

            return DeployProjectResult.refused(
                "Project %d, or the deployment named, does not exist or cannot be deployed".formatted(projectId),
                List.of());
        } catch (AbstractException abstractException) {
            log.debug("Deploying project {} was refused", projectId, abstractException);

            return DeployProjectResult.refused(getAgentMessage(abstractException), List.of());
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn("Deploying project {} failed", projectId, illegalArgumentException);

            return DeployProjectResult.refused(getAgentMessage(illegalArgumentException), List.of());
        }

        if (!deployProjectResultDTO.written()) {
            return toResult(STATUS_UNRESOLVED, UNRESOLVED_MESSAGE, deployProjectResultDTO, false);
        }

        long savedProjectDeploymentId = Objects.requireNonNull(deployProjectResultDTO.projectDeploymentId());

        try {
            projectDeploymentFacade.enableProjectDeployment(savedProjectDeploymentId, true);
        } catch (AccessDeniedException accessDeniedException) {
            log.warn("Arming deployment {} failed: {}", savedProjectDeploymentId, accessDeniedException.toString());

            return toResult(
                STATUS_ARMING_FAILED,
                ("arming failed: the caller lacks DEPLOYMENT_EDIT on deployment %d. The configuration is saved and " +
                    "the deployment is disabled; a user who holds DEPLOYMENT_EDIT must enable it.").formatted(
                        savedProjectDeploymentId),
                deployProjectResultDTO, false);
        } catch (RuntimeException exception) {
            log.warn("Arming deployment {} failed", savedProjectDeploymentId, exception);

            return toResult(
                STATUS_ARMING_FAILED,
                ("arming failed: %s. The configuration is saved and deployment %d is disabled; call deployProject " +
                    "again to retry.").formatted(getArmingMessage(exception), savedProjectDeploymentId),
                deployProjectResultDTO, false);
        }

        return toResult(STATUS_DEPLOYED, getDeployedMessage(deployProjectResultDTO), deployProjectResultDTO, true);
    }

    private @Nullable ProjectDTO fetchProject(long projectId) {
        try {
            return projectFacade.getProject(projectId);
        } catch (NoSuchElementException noSuchElementException) {
            return null;
        }
    }

    @Tool(
        description = "List the DEVELOPMENT connections of the workspace: id, name, componentName, " +
            "connectionVersion, authorizationType, credentialStatus, aiProvider and usable (valid credentials and " +
            "the caller may use it). Never parameters or credentials. Use it to choose connectionId values for " +
            "deployProject and for confirming an app's connection needs; AI-provider connections never fill a deployment slot.")
    public ConnectionListResult listAppConnections(
        @ToolParam(
            required = false,
            description = "Only connections of this component, for example slack") @Nullable String componentName,
        ToolContext toolContext) {

        ToolScope toolScope = ToolScope.of(toolContext);

        if (toolScope.refusal() != null) {
            return new ConnectionListResult(toolScope.refusal(), List.of());
        }

        try {
            return new ConnectionListResult(
                null, appFacade.getConnections(toolScope.workspaceId(), Environment.DEVELOPMENT, componentName));
        } catch (AccessDeniedException accessDeniedException) {
            return new ConnectionListResult(
                getAccessDeniedMessage(accessDeniedException, "CONNECTION_VIEW in DEVELOPMENT"), List.of());
        }
    }

    @Tool(
        description = "List the workflows an app can call in DEVELOPMENT: enabled Call-workflow workflows of " +
            "enabled deployments of the workspace, optionally of one project. Each: projectDeploymentId, " +
            "workflowUuid, workflowName, projectId, projectUuid, projectName, inputSchema. A workflow need in the " +
            "app's needs file takes projectUuid and workflowUuid. The app can call the workflow once " +
            ACCEPT_AND_FILL_NEEDS + ". Agents are not in this list; use listAppAgents.")
    public CallableWorkflowListResult listAppCallableWorkflows(
        @ToolParam(required = false, description = "Only workflows of this project") @Nullable Long projectId,
        ToolContext toolContext) {

        ToolScope toolScope = ToolScope.of(toolContext);

        if (toolScope.refusal() != null) {
            return new CallableWorkflowListResult(toolScope.refusal(), List.of());
        }

        try {
            return new CallableWorkflowListResult(
                null, appWorkflowFacade.getCallableWorkflows(toolScope.workspaceId(), projectId));
        } catch (AccessDeniedException accessDeniedException) {
            return new CallableWorkflowListResult(
                getAccessDeniedMessage(accessDeniedException, "DEPLOYMENT_VIEW in DEVELOPMENT"), List.of());
        }
    }

    @Tool(
        description = "List the AI agents an app can use in DEVELOPMENT: workflowUuid, label, projectId, " +
            "projectUuid, projectName, projectDeploymentId, projectDeploymentName. An agent answers people in a chat. "
            +
            "An agent need in the app's needs file takes projectUuid and workflowUuid. An agent without a " +
            "projectDeploymentId is not switched on in DEVELOPMENT and can only be used by an app of its own " +
            "project. The app can use the agent once " + ACCEPT_AND_FILL_NEEDS + ". What an agent can do is shown " +
            "in the app's settings in ByteChef, not here. An app that ByteChef runs shows a chat with an agent when " +
            "its source has a Chat component. A standalone app made with create-bytechef-app has a finished Chat, and "
            +
            "its AGENTS.md says how to use it; any other one uses chatHandler and useAgentChat of @bytechef/app.")
    public AgentListResult listAppAgents(
        @ToolParam(required = false, description = "Only agents of this project") @Nullable Long projectId,
        ToolContext toolContext) {

        ToolScope toolScope = ToolScope.of(toolContext);

        if (toolScope.refusal() != null) {
            return new AgentListResult(toolScope.refusal(), List.of());
        }

        try {
            return new AgentListResult(
                null, appAgentFacade.getWorkspaceAgentDeployments(toolScope.workspaceId(), projectId));
        } catch (AccessDeniedException accessDeniedException) {
            return new AgentListResult(
                getAccessDeniedMessage(accessDeniedException, "DEPLOYMENT_VIEW in DEVELOPMENT"), List.of());
        }
    }

    static String getAccessDeniedMessage(AccessDeniedException accessDeniedException, String permissions) {
        return "%s: the caller lacks a permission this tool needs (%s)".formatted(
            accessDeniedException.getMessage(), permissions);
    }

    private static Optional<ProjectVersion> fetchLastPublishedProjectVersion(ProjectDTO project) {
        return project.projectVersions()
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .max(Comparator.comparingInt(ProjectVersion::getVersion));
    }

    private List<String> getAppCallableWorkflowUuids(ProjectDTO project) {
        Optional<ProjectVersion> lastPublishedProjectVersion = fetchLastPublishedProjectVersion(project);

        if (lastPublishedProjectVersion.isEmpty()) {
            return List.of();
        }

        ProjectVersion projectVersion = lastPublishedProjectVersion.get();

        return projectWorkflowFacade
            .getProjectVersionWorkflows(Objects.requireNonNull(project.id()), projectVersion.getVersion(), false)
            .stream()
            .filter(projectWorkflowDTO -> isAppCallable(projectWorkflowDTO.getId()))
            .map(ProjectWorkflowDTO::getWorkflowUuid)
            .toList();
    }

    private static String getDeployedMessage(DeployProjectResultDTO deployProjectResultDTO) {
        String message = "Deployed and enabled. An app calls an app-callable workflow once " + ACCEPT_AND_FILL_NEEDS +
            "; each draftWorkflowId is the DRAFT that takes a visual workflow's next change (a code project changes " +
            "only through its source).";

        if (deployProjectResultDTO.removedWorkflows()
            .isEmpty()) {

            return message;
        }

        String removedWorkflows = deployProjectResultDTO.removedWorkflows()
            .stream()
            .map(removedWorkflow -> "%s (%s)".formatted(removedWorkflow.name(), removedWorkflow.workflowUuid()))
            .collect(Collectors.joining(", "));

        return message + " Workflows removed since the previous deployment: " + removedWorkflows +
            ". App needs that name them can no longer be filled: change the app's needs with 'bytechef automation " +
            "app needs set', then " + ACCEPT_AND_FILL_NEEDS + ".";
    }

    /**
     * Arming runs component trigger code, whose exceptions can carry third-party response text or request URLs, so only
     * a ByteChef-authored {@link ConfigurationException} passes its message through; anything else is reported by class
     * and left to the log.
     */
    static String getArmingMessage(RuntimeException exception) {
        if (exception instanceof ConfigurationException) {
            return getAgentMessage(exception);
        }

        Class<? extends RuntimeException> exceptionClass = exception.getClass();

        return exceptionClass.getSimpleName();
    }

    static String getAgentMessage(RuntimeException exception) {
        String message = exception.getMessage();

        if (exception instanceof AbstractException && message != null && !message.isBlank()) {
            return message;
        }

        Class<? extends RuntimeException> exceptionClass = exception.getClass();

        return exceptionClass.getSimpleName();
    }

    private static @Nullable String getInputProblem(
        @Nullable List<String> enabledWorkflows, @Nullable List<ConnectionChoice> connections,
        @Nullable Map<String, Map<String, Object>> inputs) {

        if (enabledWorkflows != null && enabledWorkflows.stream()
            .anyMatch(Objects::isNull)) {
            return "enabledWorkflows holds a null entry; pass workflow uuids only";
        }

        if (connections != null) {
            for (int index = 0; index < connections.size(); index++) {
                ConnectionChoice connectionChoice = connections.get(index);

                if (connectionChoice == null || connectionChoice.workflowUuid() == null ||
                    connectionChoice.workflowNodeName() == null || connectionChoice.key() == null ||
                    connectionChoice.connectionId() == null) {

                    return ("connections[%d] needs workflowUuid, workflowNodeName, key and connectionId, taken from " +
                        "an unresolved slot or a deployed connection").formatted(index);
                }
            }
        }

        if (inputs != null) {
            for (Map.Entry<String, Map<String, Object>> entry : inputs.entrySet()) {
                if (entry.getValue() == null) {
                    return "inputs of workflow %s must be an object of input names to values".formatted(
                        entry.getKey());
                }
            }
        }

        return null;
    }

    private List<DeploymentChoice> getDevelopmentDeployments(long workspaceId, long projectId) {
        return projectDeploymentFacade
            .getWorkspaceProjectDeployments(
                workspaceId, (long) Environment.DEVELOPMENT.ordinal(), projectId, null, false)
            .stream()
            .map(projectDeploymentDTO -> new DeploymentChoice(
                Objects.requireNonNull(projectDeploymentDTO.id()), projectDeploymentDTO.name()))
            .toList();
    }

    private boolean isAppCallable(String workflowId) {
        CallableWorkflowCheck callableWorkflowCheck = callableWorkflowChecker.check(workflowId);

        return callableWorkflowCheck.callable();
    }

    private static List<DeploymentConnectionChoiceDTO> toConnectionChoiceDTOs(
        @Nullable List<ConnectionChoice> connections) {

        if (connections == null) {
            return List.of();
        }

        return connections.stream()
            .map(connectionChoice -> new DeploymentConnectionChoiceDTO(
                connectionChoice.workflowUuid(), connectionChoice.workflowNodeName(), connectionChoice.key(),
                Objects.requireNonNull(connectionChoice.connectionId())))
            .toList();
    }

    private static Map<String, Map<String, ?>> toInputs(@Nullable Map<String, Map<String, Object>> inputs) {
        if (inputs == null) {
            return Map.of();
        }

        return new HashMap<>(inputs);
    }

    private DeployProjectResult toResult(
        String status, String message, DeployProjectResultDTO deployProjectResultDTO, boolean enabled) {

        List<DeployedWorkflow> deployedWorkflows = new ArrayList<>();

        for (DeployProjectResultDTO.DeployedWorkflow deployedWorkflow : deployProjectResultDTO.workflows()) {
            CallableWorkflowCheck callableWorkflowCheck = callableWorkflowChecker.check(deployedWorkflow.workflowId());

            deployedWorkflows.add(
                new DeployedWorkflow(
                    deployedWorkflow.workflowUuid(), deployedWorkflow.name(), deployedWorkflow.enabled(),
                    callableWorkflowCheck.callable(), callableWorkflowCheck.inputSchema(),
                    deployedWorkflow.draftWorkflowId(), deployedWorkflow.connections()));
        }

        return new DeployProjectResult(
            status, message, deployProjectResultDTO.projectDeploymentId(), deployProjectResultDTO.projectVersion(),
            enabled, deployedWorkflows, deployProjectResultDTO.removedWorkflows(),
            deployProjectResultDTO.unresolvedConnections(), deployProjectResultDTO.missingInputs(), List.of());
    }

    public record ConnectionChoice(
        @ToolParam(
            required = true,
            description = "The uuid of the workflow the slot belongs to") @Nullable String workflowUuid,
        @ToolParam(required = true, description = "The workflow node of the slot") @Nullable String workflowNodeName,
        @ToolParam(required = true, description = "The connection key of the slot") @Nullable String key,
        @ToolParam(required = true, description = "The connection to put in the slot") @Nullable Long connectionId) {
    }

    @SuppressFBWarnings("EI")
    public record AgentListResult(@Nullable String error, List<AppBindableAgentDTO> agents) {
    }

    @SuppressFBWarnings("EI")
    public record CallableWorkflowListResult(@Nullable String error, List<AppCallableWorkflowDTO> workflows) {
    }

    @SuppressFBWarnings("EI")
    public record ConnectionListResult(@Nullable String error, List<AppWorkspaceConnectionDTO> connections) {
    }

    @SuppressFBWarnings("EI")
    public record DeployedWorkflow(
        String workflowUuid, String name, boolean enabled, boolean appCallable, @Nullable String inputSchema,
        @Nullable String draftWorkflowId, List<DeployedConnection> connections) {
    }

    public record DeploymentChoice(long projectDeploymentId, String name) {
    }

    @SuppressFBWarnings("EI")
    public record DeployProjectResult(
        String status, @Nullable String message, @Nullable Long projectDeploymentId,
        @Nullable Integer projectVersion, boolean enabled, List<DeployedWorkflow> workflows,
        List<RemovedWorkflow> removedWorkflows, List<UnresolvedConnection> unresolvedConnections,
        List<MissingInput> missingInputs, List<DeploymentChoice> deployments) {

        static DeployProjectResult refused(@Nullable String message, List<DeploymentChoice> deployments) {
            return new DeployProjectResult(
                STATUS_REFUSED, message, null, null, false, List.of(), List.of(), List.of(), List.of(), deployments);
        }
    }

    record ToolScope(long workspaceId, @Nullable String refusal) {

        static ToolScope of(@Nullable ToolContext toolContext) {
            AutomationToolInvocationContext automationToolInvocationContext =
                AutomationToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = automationToolInvocationContext == null
                ? null : automationToolInvocationContext.workspaceId();

            if (workspaceId == null) {
                return new ToolScope(0, "Workspace context unavailable; pass workspaceId");
            }

            int environmentOrdinal = AutomationToolInvocationContext.resolveEnvironmentOrDefault(
                automationToolInvocationContext);

            if (environmentOrdinal != Environment.DEVELOPMENT.ordinal()) {
                return new ToolScope(workspaceId, DEVELOPMENT_ONLY);
            }

            return new ToolScope(workspaceId, null);
        }
    }
}
