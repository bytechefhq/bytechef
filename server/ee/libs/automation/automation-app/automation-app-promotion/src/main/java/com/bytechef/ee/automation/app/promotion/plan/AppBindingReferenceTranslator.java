/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.security.AppProjectVisibility;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections.BindableApiCollection;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Translates the workflow and API collection bindings of a source app instance into the target environment. App
 * promotion never creates, syncs or changes a project deployment or an API collection: it only finds their counterparts
 * (the deployment by uuid, the workflow by uuid inside it, the collection by lineage uuid) and checks them the way
 * binding them by hand does today. A reference that cannot be translated comes back with the warning that says why.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppBindingReferenceTranslator {

    private final ApiCollectionService apiCollectionService;
    private final AppBindableApiCollections appBindableApiCollections;
    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppProjectVisibility appProjectVisibility;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public AppBindingReferenceTranslator(
        ApiCollectionService apiCollectionService, AppBindableApiCollections appBindableApiCollections,
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppProjectVisibility appProjectVisibility,
        ProjectDeploymentService projectDeploymentService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.apiCollectionService = apiCollectionService;
        this.appBindableApiCollections = appBindableApiCollections;
        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appProjectVisibility = appProjectVisibility;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    public TranslatedWorkflow translateWorkflow(AppWorkflow source, AppInstance target) {
        return translateWorkflow(source, target.getWorkspaceId(), target.getEnvironment());
    }

    public TranslatedWorkflow translateWorkflow(AppWorkflow source, long workspaceId, Environment targetEnvironment) {
        String workflowKey = source.getWorkflowKey();
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);

        Optional<ProjectDeployment> sourceProjectDeployment =
            projectDeploymentService.fetchProjectDeployment(source.getProjectDeploymentId());

        if (sourceProjectDeployment.isEmpty()) {
            return TranslatedWorkflow.skipped(
                "Workflow %s is not promoted: its project deployment no longer exists".formatted(workflowKey));
        }

        ProjectDeployment testedProjectDeployment = sourceProjectDeployment.get();

        Optional<ProjectDeployment> counterpartProjectDeployment = projectDeploymentService.fetchProjectDeployment(
            testedProjectDeployment.getUuid(), targetEnvironment);

        if (counterpartProjectDeployment.isEmpty()) {
            return TranslatedWorkflow.skipped(
                "Workflow %s is not promoted: deployment %s does not exist in %s; promote the deployment first"
                    .formatted(workflowKey, testedProjectDeployment.getName(), environmentName));
        }

        ProjectDeployment targetProjectDeployment = counterpartProjectDeployment.get();

        Optional<Project> project = projectService.fetchProject(targetProjectDeployment.getProjectId());

        if (project.isEmpty()) {
            return TranslatedWorkflow.skipped(
                "Workflow %s is not promoted: the project of deployment %s in %s no longer exists".formatted(
                    workflowKey, targetProjectDeployment.getName(), environmentName));
        }

        Project targetProject = project.get();

        if (!appProjectVisibility.isVisible(workspaceId, targetProject)) {
            return TranslatedWorkflow.skipped(
                "Workflow %s is not promoted: you cannot see project %s".formatted(
                    workflowKey, targetProject.getName()));
        }

        long targetProjectDeploymentId = targetProjectDeployment.getId();
        String workflowUuid = source.getWorkflowUuid();

        Optional<CallableWorkflow> callableWorkflow = appCallableWorkflowResolver.resolve(
            workspaceId, targetEnvironment, targetProjectDeploymentId, workflowUuid);

        if (callableWorkflow.isEmpty()) {
            if (!containsWorkflow(targetProjectDeploymentId, workflowUuid)) {
                return TranslatedWorkflow.skipped(
                    "Workflow %s is not promoted: deployment %s in %s does not contain it; promote the deployment first"
                        .formatted(workflowKey, targetProjectDeployment.getName(), environmentName));
            }

            return TranslatedWorkflow.skipped(
                "Workflow %s is not promoted: deployment %s in %s does not let apps call it; enable the deployment"
                    .formatted(workflowKey, targetProjectDeployment.getName(), environmentName));
        }

        VersionMismatch versionMismatch = null;

        if (targetProjectDeployment.getProjectVersion() < testedProjectDeployment.getProjectVersion()) {
            versionMismatch = new VersionMismatch(
                targetProjectDeployment.getUuid(), targetProjectDeployment.getName(),
                testedProjectDeployment.getProjectVersion(), targetProjectDeployment.getProjectVersion());
        }

        return new TranslatedWorkflow(
            targetProjectDeploymentId, targetProjectDeployment.getUuid(), workflowUuid, versionMismatch, null);
    }

    public TranslatedApiCollection translateApiCollection(AppApiCollection source, AppInstance target) {
        return translateApiCollection(source, target.getWorkspaceId(), target.getEnvironment());
    }

    public TranslatedApiCollection translateApiCollection(
        AppApiCollection source, long workspaceId, Environment targetEnvironment) {

        long sourceApiCollectionId = source.getApiCollectionId();
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);

        Optional<ApiCollection> sourceApiCollection = apiCollectionService.fetchApiCollection(sourceApiCollectionId);

        if (sourceApiCollection.isEmpty()) {
            return new TranslatedApiCollection(
                null, null, null,
                "API collection %s is not promoted: it no longer exists".formatted(sourceApiCollectionId));
        }

        ApiCollection testedApiCollection = sourceApiCollection.get();

        UUID lineageUuid = testedApiCollection.getUuid();
        String name = testedApiCollection.getName();

        Optional<ApiCollection> counterpartApiCollection =
            apiCollectionService.fetchApiCollection(lineageUuid, targetEnvironment);

        if (counterpartApiCollection.isEmpty()) {
            return new TranslatedApiCollection(
                lineageUuid, name, null,
                "API collection %s does not exist in %s; promote it first".formatted(name, environmentName));
        }

        ApiCollection targetApiCollection = counterpartApiCollection.get();

        Long targetApiCollectionId = targetApiCollection.getId();

        List<BindableApiCollection> bindableApiCollections =
            appBindableApiCollections.getVisibleBindableApiCollections(workspaceId, targetEnvironment);

        boolean bindable = bindableApiCollections.stream()
            .map(BindableApiCollection::apiCollection)
            .map(ApiCollection::getId)
            .anyMatch(apiCollectionId -> Objects.equals(apiCollectionId, targetApiCollectionId));

        if (!bindable) {
            return new TranslatedApiCollection(
                lineageUuid, name, null,
                "API collection %s is not promoted: you cannot see it in %s, or it is not deployed there".formatted(
                    name, environmentName));
        }

        return new TranslatedApiCollection(lineageUuid, name, targetApiCollectionId, null);
    }

    private boolean containsWorkflow(long projectDeploymentId, String workflowUuid) {
        try {
            Optional<String> workflowId =
                projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, workflowUuid);

            return workflowId.isPresent();
        } catch (IllegalArgumentException illegalArgumentException) {
            return false;
        }
    }

    public record TranslatedWorkflow(
        @Nullable Long projectDeploymentId, @Nullable UUID deploymentUuid, @Nullable String workflowUuid,
        @Nullable VersionMismatch versionMismatch, @Nullable String skipWarning) {

        static TranslatedWorkflow skipped(String skipWarning) {
            return new TranslatedWorkflow(null, null, null, null, skipWarning);
        }

        public boolean isSkipped() {
            return skipWarning != null;
        }
    }

    public record VersionMismatch(
        UUID deploymentUuid, String deploymentName, int testedProjectVersion, int targetProjectVersion) {
    }

    public record TranslatedApiCollection(
        @Nullable UUID lineageUuid, @Nullable String name, @Nullable Long apiCollectionId,
        @Nullable String skipWarning) {

        public boolean isSkipped() {
            return skipWarning != null;
        }
    }
}
