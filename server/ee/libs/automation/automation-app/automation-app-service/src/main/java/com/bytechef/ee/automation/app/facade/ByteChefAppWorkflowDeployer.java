/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.contributor.ProjectContentChangeChecker;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.MissingInput;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.UnresolvedConnection;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.HostedChatTriggers;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.definition.WorkflowNodeType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class ByteChefAppWorkflowDeployer {

    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ObjectProvider<ComponentConnectionFacade> componentConnectionFacadeProvider;
    private final ObjectProvider<ProjectContentChangeChecker> projectContentChangeCheckerProvider;
    private final ObjectProvider<ProjectDeploymentFacade> projectDeploymentFacadeProvider;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ObjectProvider<ProjectFacade> projectFacadeProvider;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    ByteChefAppWorkflowDeployer(
        AppService appService, AppVersionService appVersionService,
        ObjectProvider<ComponentConnectionFacade> componentConnectionFacadeProvider,
        ObjectProvider<ProjectContentChangeChecker> projectContentChangeCheckerProvider,
        ObjectProvider<ProjectDeploymentFacade> projectDeploymentFacadeProvider,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ObjectProvider<ProjectFacade> projectFacadeProvider, ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.appService = appService;
        this.appVersionService = appVersionService;
        this.componentConnectionFacadeProvider = componentConnectionFacadeProvider;
        this.projectContentChangeCheckerProvider = projectContentChangeCheckerProvider;
        this.projectDeploymentFacadeProvider = projectDeploymentFacadeProvider;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectFacadeProvider = projectFacadeProvider;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    boolean areWorkflowsDeployed(App app, AppInstance preview) {
        Long projectDeploymentId = preview.getWorkflowProjectDeploymentId();

        if (projectDeploymentId == null) {
            return false;
        }

        Optional<ProjectDeployment> projectDeployment = projectDeploymentService
            .fetchProjectDeployment(projectDeploymentId)
            .filter(ProjectDeployment::isEnabled);

        if (projectDeployment.isEmpty()) {
            return false;
        }

        Project project = projectService.getProject(app.getProjectId());

        Set<String> neededWorkflowUuids = getNeededWorkflowUuids(app, project);

        return neededWorkflowUuids.isEmpty() ||
            isCurrent(
                projectDeploymentId, neededWorkflowUuids, getDefinitions(project, project.getLastProjectVersion()));
    }

    WorkflowDeployment deploy(
        App app, AppInstance preview, @Nullable AppBuilderPlan appBuilderPlan, Set<String> plannedWorkflowUuids) {

        Project project = projectService.getProject(app.getProjectId());

        Set<String> neededWorkflowUuids = getNeededWorkflowUuids(app, project);

        if (neededWorkflowUuids.isEmpty()) {
            return new WorkflowDeployment(
                Outcome.NOTHING_TO_DEPLOY,
                "The app needs no workflow and no agent of its own project, so nothing was deployed", null, false);
        }

        Map<String, String> draftDefinitions = getDefinitions(project, project.getLastProjectVersion());
        List<ProjectDeployment> projectDeployments = getDevelopmentProjectDeployments(project);

        Long currentProjectDeploymentId = getCurrentProjectDeploymentId(
            preview, projectDeployments, neededWorkflowUuids, draftDefinitions);

        if (currentProjectDeploymentId != null) {
            return new WorkflowDeployment(Outcome.DEPLOYED, null, currentProjectDeploymentId, false);
        }

        Set<String> otherContents = getOtherContents(app, project, plannedWorkflowUuids);
        List<String> reasons = getApprovalReasons(app, appBuilderPlan, otherContents);

        if (isPublishNeeded(project, draftDefinitions)) {
            reasons.addAll(getPublishReasons(project, plannedWorkflowUuids, otherContents));

            if (!reasons.isEmpty()) {
                return newPublishNeedsApproval(reasons, project, projectDeployments, neededWorkflowUuids);
            }

            ProjectFacade projectFacade = projectFacadeProvider.getObject();

            projectFacade.publishProjectWithDraftWorkflows(project.getId(), null, false);

            project = projectService.getProject(project.getId());
        }

        reasons.addAll(getPublishedContentReasons(project, plannedWorkflowUuids, otherContents));
        reasons.addAll(getExistingDeploymentReasons(projectDeployments));
        reasons.addAll(getOpenChoices(getPublishedProjectWorkflows(project)));

        if (!reasons.isEmpty()) {
            return newDeploymentNeedsApproval(reasons, project, projectDeployments, neededWorkflowUuids);
        }

        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacadeProvider.getObject();

        DeployProjectResultDTO deployProjectResult = projectDeploymentFacade.deployProject(
            project.getId(), null, List.copyOf(neededWorkflowUuids), List.of(), Map.of());

        if (!deployProjectResult.written()) {
            return newDeploymentNeedsApproval(
                getNotWrittenReasons(deployProjectResult), project, projectDeployments, neededWorkflowUuids);
        }

        long projectDeploymentId = Objects.requireNonNull(
            deployProjectResult.projectDeploymentId(), "projectDeploymentId");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        return new WorkflowDeployment(Outcome.DEPLOYED, null, projectDeploymentId, true);
    }

    OpenPlanSteps getOpenPlanSteps(
        App app, @Nullable AppBuilderPlan appBuilderPlan, Set<String> plannedWorkflowUuids,
        boolean workflowPending) {

        List<String> planReasons = getApprovalReasons(app, appBuilderPlan, Set.of());

        if (!planReasons.isEmpty()) {
            return OpenPlanSteps.NONE;
        }

        Project project = projectService.getProject(app.getProjectId());

        Set<String> otherContents = getOtherContents(app, project, plannedWorkflowUuids);
        List<String> reasons = getApprovalReasons(app, appBuilderPlan, otherContents);

        if (!reasons.isEmpty()) {
            return OpenPlanSteps.NONE;
        }

        boolean publishNeeded = workflowPending ||
            isPublishNeeded(project, getDefinitions(project, project.getLastProjectVersion()));

        List<String> publishReasons = List.of();

        if (publishNeeded) {
            publishReasons = getPublishReasons(project, plannedWorkflowUuids, otherContents);
        } else {
            reasons.addAll(getPublishedContentReasons(project, plannedWorkflowUuids, otherContents));
        }

        reasons.addAll(getExistingDeploymentReasons(getDevelopmentProjectDeployments(project)));

        return new OpenPlanSteps(publishNeeded && publishReasons.isEmpty(), reasons.isEmpty());
    }

    static Set<String> getNeededWorkflowUuids(App app, Project project) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (acceptedNeeds == null) {
            return Set.of();
        }

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();
        Set<String> workflowUuids = new LinkedHashSet<>();

        for (WorkflowNeed workflowNeed : workflowNeeds.values()) {
            if (Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
                workflowUuids.add(workflowNeed.workflowUuid());
            }
        }

        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();

        for (AgentNeed agentNeed : agentNeeds.values()) {
            if (Objects.equals(project.getUuid(), String.valueOf(agentNeed.projectUuid()))) {
                workflowUuids.add(agentNeed.workflowUuid());
            }
        }

        return workflowUuids;
    }

    private Optional<ProjectDeploymentWorkflow> fetchEnabledProjectDeploymentWorkflow(
        long projectDeploymentId, String workflowUuid) {

        return projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, workflowUuid)
            .flatMap(workflowId -> projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(
                projectDeploymentId, workflowId))
            .filter(ProjectDeploymentWorkflow::isEnabled);
    }

    private List<String> getApprovalReasons(
        App app, @Nullable AppBuilderPlan appBuilderPlan, Set<String> otherContents) {

        List<String> reasons = new ArrayList<>();

        if (appBuilderPlan == null || !appBuilderPlan.isProjectCreated()) {
            reasons.add("the project existed before the plan");
        } else if (appBuilderPlan.isPlanDeploymentDone()) {
            reasons.add("the one deployment that the plan covers is already done");
        }

        if (app.hasAcceptedContent()) {
            reasons.add("the screens of the app would be published too");
        }

        if (!otherContents.isEmpty()) {
            reasons.add("the project also holds " + String.join(", ", otherContents));
        }

        return reasons;
    }

    private @Nullable Long getCurrentProjectDeploymentId(
        AppInstance preview, List<ProjectDeployment> projectDeployments, Set<String> neededWorkflowUuids,
        Map<String, String> draftDefinitions) {

        List<Long> currentProjectDeploymentIds = projectDeployments.stream()
            .filter(ProjectDeployment::isEnabled)
            .map(ProjectDeployment::getId)
            .filter(projectDeploymentId -> isCurrent(projectDeploymentId, neededWorkflowUuids, draftDefinitions))
            .toList();

        Long previewProjectDeploymentId = preview.getWorkflowProjectDeploymentId();

        if (previewProjectDeploymentId != null && currentProjectDeploymentIds.contains(previewProjectDeploymentId)) {
            return previewProjectDeploymentId;
        }

        return currentProjectDeploymentIds.isEmpty() ? null : currentProjectDeploymentIds.getFirst();
    }

    private Map<String, String> getDefinitions(Project project, int projectVersion) {
        Map<String, String> definitions = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(
            project.getId(), projectVersion)) {

            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            definitions.put(projectWorkflow.getUuidAsString(), workflow.getDefinition());
        }

        return definitions;
    }

    private List<ProjectDeployment> getDevelopmentProjectDeployments(Project project) {
        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(
            false, Environment.DEVELOPMENT, project.getId(), null, null);

        if (projectDeployments.isEmpty()) {
            return projectDeployments;
        }

        List<Long> projectDeploymentIds = projectDeployments.stream()
            .map(ProjectDeployment::getId)
            .toList();

        Map<Long, ProjectDeploymentOwnerReference> ownerReferences =
            projectOwnershipService.getProjectDeploymentOwnerReferences(projectDeploymentIds);

        return projectDeployments.stream()
            .filter(projectDeployment -> !ownerReferences.containsKey(projectDeployment.getId()))
            .toList();
    }

    private List<String> getDisabledWorkflowIds(long projectDeploymentId, Set<String> workflowUuids) {
        List<String> disabledWorkflowIds = new ArrayList<>();

        for (String workflowUuid : workflowUuids) {
            Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
                projectDeploymentId, workflowUuid);

            boolean enabled = workflowIdOptional
                .flatMap(workflowId -> projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(
                    projectDeploymentId, workflowId))
                .map(ProjectDeploymentWorkflow::isEnabled)
                .orElse(false);

            if (!enabled) {
                workflowIdOptional.ifPresent(disabledWorkflowIds::add);
            }
        }

        return disabledWorkflowIds;
    }

    private static List<String> getExistingDeploymentReasons(List<ProjectDeployment> projectDeployments) {
        return projectDeployments.isEmpty()
            ? List.of() : List.of("the project already has a Development deployment");
    }

    private static List<String> getNotWrittenReasons(DeployProjectResultDTO deployProjectResult) {
        List<String> reasons = new ArrayList<>();

        for (UnresolvedConnection unresolvedConnection : deployProjectResult.unresolvedConnections()) {
            reasons.add(
                "the workflow '%s' needs a %s connection in the step '%s'".formatted(
                    unresolvedConnection.workflowName(), unresolvedConnection.componentName(),
                    unresolvedConnection.workflowNodeName()));
        }

        for (MissingInput missingInput : deployProjectResult.missingInputs()) {
            reasons.add(
                "the workflow with the workflowUuid %s needs a value for the input '%s'".formatted(
                    missingInput.workflowUuid(), missingInput.name()));
        }

        return reasons;
    }

    private List<String> getOpenChoices(List<ProjectWorkflow> projectWorkflows) {
        ComponentConnectionFacade componentConnectionFacade = componentConnectionFacadeProvider.getObject();
        List<String> openChoices = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            String label = getLabel(projectWorkflow, workflow);

            List<ComponentConnection> componentConnections =
                componentConnectionFacade.getWorkflowComponentConnections(projectWorkflow.getWorkflowId());

            for (ComponentConnection componentConnection : componentConnections) {

                openChoices.add(
                    "%s uses a %s connection in the step '%s'".formatted(
                        label, componentConnection.componentName(), componentConnection.workflowNodeName()));
            }

            for (Workflow.Input input : workflow.getInputs()) {
                if (input.required()) {
                    openChoices.add("%s needs a value for the input '%s'".formatted(label, input.name()));
                }
            }

            for (WorkflowTrigger workflowTrigger : WorkflowTrigger.ofEnabled(workflow)) {
                if (!isCallTrigger(workflowTrigger) && !isAgentChatTrigger(projectWorkflow, workflowTrigger)) {
                    openChoices.add(
                        "%s also starts by itself through the trigger '%s' (%s)".formatted(
                            label, workflowTrigger.getName(), workflowTrigger.getType()));
                }
            }
        }

        return openChoices;
    }

    private Set<String> getOtherContents(App app, Project project, Set<String> plannedWorkflowUuids) {
        Set<String> otherContents = getUnplannedWorkflowLabels(
            projectWorkflowService.getProjectWorkflows(project.getId(), project.getLastProjectVersion()),
            plannedWorkflowUuids);

        for (App projectApp : appService.getProjectApps(project.getId())) {
            if (!Objects.equals(projectApp.getId(), app.getId())) {
                otherContents.add(getLabel(projectApp));
            }
        }

        return otherContents;
    }

    private List<String> getPublishReasons(
        Project project, Set<String> plannedWorkflowUuids, Set<String> otherContents) {

        if (project.getLastPublishedProjectVersion() == null) {
            return List.of();
        }

        List<String> reasons = new ArrayList<>();

        reasons.add("the project was already published");
        reasons.addAll(getPublishedContentReasons(project, plannedWorkflowUuids, otherContents));

        return reasons;
    }

    private List<String> getPublishedContentReasons(
        Project project, Set<String> plannedWorkflowUuids, Set<String> otherContents) {

        ProjectVersion publishedProjectVersion = Objects.requireNonNull(project.getLastPublishedProjectVersion());

        Set<String> publishedContents = getUnplannedWorkflowLabels(
            getPublishedProjectWorkflows(project), plannedWorkflowUuids);

        List<Long> appIds = appVersionService
            .getProjectAppVersions(project.getId(), publishedProjectVersion.getVersion())
            .stream()
            .map(AppVersion::getAppId)
            .toList();

        for (App publishedApp : appService.getAppsByIds(appIds)) {
            publishedContents.add(getLabel(publishedApp));
        }

        publishedContents.removeAll(otherContents);

        return publishedContents.isEmpty()
            ? List.of()
            : List.of("the published version of the project holds " + String.join(", ", publishedContents));
    }

    private List<ProjectWorkflow> getPublishedProjectWorkflows(Project project) {
        ProjectVersion publishedProjectVersion = Objects.requireNonNull(project.getLastPublishedProjectVersion());

        return projectWorkflowService.getProjectWorkflows(project.getId(), publishedProjectVersion.getVersion());
    }

    private Set<String> getUnplannedWorkflowLabels(
        List<ProjectWorkflow> projectWorkflows, Set<String> plannedWorkflowUuids) {

        Set<String> labels = new LinkedHashSet<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            if (!plannedWorkflowUuids.contains(projectWorkflow.getUuidAsString())) {
                labels.add(getLabel(projectWorkflow, workflowService.getWorkflow(projectWorkflow.getWorkflowId())));
            }
        }

        return labels;
    }

    private static String getLabel(App app) {
        return "the app '%s'".formatted(app.getName());
    }

    private static String getLabel(ProjectWorkflow projectWorkflow, Workflow workflow) {
        String kind = switch (projectWorkflow.getType()) {
            case AI_AGENT -> "agent";
            case DATA_SYNC -> "data sync";
            case WORKFLOW -> "workflow";
        };

        return "the %s '%s'".formatted(kind, workflow.getLabel());
    }

    private static boolean isAgentChatTrigger(ProjectWorkflow projectWorkflow, WorkflowTrigger workflowTrigger) {
        return projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT &&
            HostedChatTriggers.isChatTriggerType(workflowTrigger.getType());
    }

    private static boolean isCallTrigger(WorkflowTrigger workflowTrigger) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        return Objects.equals(workflowNodeType.name(), WorkflowConstants.WORKFLOW) &&
            Objects.equals(workflowNodeType.operation(), WorkflowConstants.NEW_WORKFLOW_CALL);
    }

    private boolean isCurrent(
        long projectDeploymentId, Set<String> neededWorkflowUuids, Map<String, String> draftDefinitions) {

        for (String workflowUuid : neededWorkflowUuids) {
            Optional<Workflow> deployedWorkflow = fetchEnabledProjectDeploymentWorkflow(
                projectDeploymentId, workflowUuid)
                    .map(ProjectDeploymentWorkflow::getWorkflowId)
                    .map(workflowService::getWorkflow);

            if (deployedWorkflow.isEmpty()) {
                return false;
            }

            Workflow workflow = deployedWorkflow.get();

            if (!Objects.equals(workflow.getDefinition(), draftDefinitions.get(workflowUuid))) {
                return false;
            }
        }

        return true;
    }

    private boolean isPublishNeeded(Project project, Map<String, String> draftDefinitions) {
        ProjectVersion publishedProjectVersion = project.getLastPublishedProjectVersion();

        if (publishedProjectVersion == null) {
            return true;
        }

        if (!draftDefinitions.equals(getDefinitions(project, publishedProjectVersion.getVersion()))) {
            return true;
        }

        return projectContentChangeCheckerProvider.stream()
            .anyMatch(projectContentChangeChecker -> projectContentChangeChecker.hasUnpublishedChanges(
                project.getId(), project.getLastProjectVersion(), publishedProjectVersion.getVersion()));
    }

    private WorkflowDeployment newDeploymentNeedsApproval(
        List<String> reasons, Project project, List<ProjectDeployment> projectDeployments,
        Set<String> neededWorkflowUuids) {

        ProjectVersion publishedProjectVersion = Objects.requireNonNull(project.getLastPublishedProjectVersion());

        String message =
            "The deployment needs the approval of the person: %s. Call %s. After that, deploy the workflows again"
                .formatted(
                    String.join("; ", reasons),
                    toDeploymentCalls(
                        project, publishedProjectVersion.getVersion(), projectDeployments, neededWorkflowUuids));

        return new WorkflowDeployment(Outcome.DEPLOYMENT_NEEDS_APPROVAL, message, null, false);
    }

    private WorkflowDeployment newPublishNeedsApproval(
        List<String> reasons, Project project, List<ProjectDeployment> projectDeployments,
        Set<String> neededWorkflowUuids) {

        String message =
            ("Publishing the project needs the approval of the person: %s. Call getProjectPublishReview with projectId "
                +
                "%s, then publishProjectWithApps with the publishArguments it answers, then %s. After that, deploy " +
                "the workflows again").formatted(
                    String.join("; ", reasons), project.getId(),
                    toDeploymentCalls(project, null, projectDeployments, neededWorkflowUuids));

        return new WorkflowDeployment(Outcome.PUBLISH_NEEDS_APPROVAL, message, null, false);
    }

    private String toDeploymentCalls(
        Project project, @Nullable Integer publishedVersion, List<ProjectDeployment> projectDeployments,
        Set<String> neededWorkflowUuids) {

        if (projectDeployments.isEmpty()) {
            return ("createProjectDeployment with projectId %s, projectVersion %s and environment DEVELOPMENT, then " +
                "toggleProjectDeployment with the projectDeploymentId it answers and enabled true").formatted(
                    project.getId(), toVersionText(publishedVersion));
        }

        return projectDeployments.stream()
            .map(projectDeployment -> toDeploymentCalls(projectDeployment, publishedVersion, neededWorkflowUuids))
            .collect(Collectors.joining(", or "));
    }

    private String toDeploymentCalls(
        ProjectDeployment projectDeployment, @Nullable Integer publishedVersion, Set<String> neededWorkflowUuids) {

        long projectDeploymentId = projectDeployment.getId();
        List<String> calls = new ArrayList<>();

        if (publishedVersion != null && projectDeployment.getProjectVersion() == publishedVersion) {
            for (String workflowId : getDisabledWorkflowIds(projectDeploymentId, neededWorkflowUuids)) {
                calls.add(
                    "updateProjectDeploymentWorkflow with projectDeploymentId %s, workflowId %s and enabled true"
                        .formatted(projectDeploymentId, workflowId));
            }
        } else {
            calls.add(
                "rollbackProjectDeployment with projectDeploymentId %s and projectVersion %s".formatted(
                    projectDeploymentId, toVersionText(publishedVersion)));
        }

        if (!projectDeployment.isEnabled()) {
            calls.add(
                "toggleProjectDeployment with projectDeploymentId %s and enabled true".formatted(
                    projectDeploymentId));
        }

        return String.join(", then ", calls);
    }

    private static String toVersionText(@Nullable Integer publishedVersion) {
        return publishedVersion == null
            ? "set to the publishedVersion that publishProjectWithApps answers" : String.valueOf(publishedVersion);
    }

    record OpenPlanSteps(boolean publishOpen, boolean deploymentOpen) {

        static final OpenPlanSteps NONE = new OpenPlanSteps(false, false);
    }

    record WorkflowDeployment(
        Outcome outcome, @Nullable String message, @Nullable Long projectDeploymentId, boolean planUsed) {
    }
}
