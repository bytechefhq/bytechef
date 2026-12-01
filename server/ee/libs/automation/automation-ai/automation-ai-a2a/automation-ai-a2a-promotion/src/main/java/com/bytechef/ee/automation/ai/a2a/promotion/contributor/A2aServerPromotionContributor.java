/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.contributor;

import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.a2a.service.A2aProjectService;
import com.bytechef.automation.ai.a2a.service.A2aProjectWorkflowService;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.AiServerProjectStore;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.SourceProjectView;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.TargetProject;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.Mapping;
import com.bytechef.ee.automation.configuration.promotion.deployment.PromotionPreviews;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class A2aServerPromotionContributor implements EnvironmentPromotionContributor {

    public static final String RESOURCE_TYPE = "A2A_SERVER";

    private static final String PROJECT_ASSET_TYPE = "A2A_PROJECT";

    private final A2aProjectFacade a2aProjectFacade;
    private final A2aProjectService a2aProjectService;
    private final A2aProjectWorkflowService a2aProjectWorkflowService;
    private final A2aServerFacade a2aServerFacade;
    private final A2aServerService a2aServerService;
    private final WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;
    private final ConnectionService connectionService;
    private final ProjectDeploymentPromoter projectDeploymentPromoter;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final AiServerProjectPromoter aiServerProjectPromoter;
    private final String publicUrl;

    @SuppressFBWarnings("EI")
    public A2aServerPromotionContributor(
        A2aProjectFacade a2aProjectFacade, A2aProjectService a2aProjectService,
        A2aProjectWorkflowService a2aProjectWorkflowService, A2aServerFacade a2aServerFacade,
        A2aServerService a2aServerService,
        ApplicationProperties applicationProperties,
        WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper,
        ConnectionService connectionService, ProjectDeploymentPromoter projectDeploymentPromoter,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        AiServerProjectPromoter aiServerProjectPromoter) {

        this.a2aProjectFacade = a2aProjectFacade;
        this.a2aProjectService = a2aProjectService;
        this.a2aProjectWorkflowService = a2aProjectWorkflowService;
        this.a2aServerFacade = a2aServerFacade;
        this.a2aServerService = a2aServerService;
        this.workspaceConnectionEnvironmentMapper = workspaceConnectionEnvironmentMapper;
        this.connectionService = connectionService;
        this.projectDeploymentPromoter = projectDeploymentPromoter;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.aiServerProjectPromoter = aiServerProjectPromoter;
        this.publicUrl = applicationProperties.getPublicUrl();
    }

    @Override
    public String getResourceType() {
        return RESOURCE_TYPE;
    }

    @Override
    public PlatformType getPlatformType() {
        return PlatformType.AUTOMATION;
    }

    @Override
    @PreAuthorize("hasPermission(@a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(#sourceId), 'Workspace', 'A2A_CREATE')")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        A2aServer source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        List<SourceProject> sourceProjects = sourceProjects(source);

        validatePromotable(sourceProjects);

        long workspaceId = workspaceId(sourceProjects);
        Optional<A2aServer> existingA2aServer = findTarget(source, targetEnvironment);
        List<PromotionChange> changes = predictChanges(sourceProjects, existingA2aServer.orElse(null));
        List<String> warnings = new ArrayList<>();

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId;

        if (existingA2aServer.isPresent()) {
            targetProjectsByProjectId = targetProjects(existingA2aServer.get());
        } else {
            targetProjectsByProjectId = new LinkedHashMap<>();

            warnings.add("The promoted server is created disabled; enable it after reviewing its connections.");
            warnings.add("A new server URL and secret key will be generated for the promoted server.");
        }

        List<SourceBinding> sourceBindings = new ArrayList<>();
        Map<Long, Long> existingTargetBindings = new LinkedHashMap<>();

        for (SourceProject sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            long projectId = AiServerProjectPromoter.getProjectId(sourceProjectDeployment);

            sourceBindings.addAll(projectDeploymentPromoter.collectSourceBindings(sourceProjectDeployment));

            TargetProject targetProject =
                AiServerProjectPromoter.pollTargetProject(targetProjectsByProjectId, projectId);

            if (targetProject != null) {
                ProjectDeployment targetProjectDeployment = targetProject.projectDeployment();

                AiServerProjectPromoter.putAllIfAbsent(
                    existingTargetBindings,
                    projectDeploymentPromoter.existingTargetBindings(
                        sourceProjectDeployment, targetProjectDeployment));
            }
        }

        return new EnvironmentPromotionPreview(
            RESOURCE_TYPE, sourceId, source.getEnvironment(), targetEnvironment,
            existingA2aServer.map(A2aServer::getId)
                .orElse(null),
            existingA2aServer.map(A2aServer::getName)
                .orElse(null),
            PromotionPreviews.connectionMappings(
                sourceBindings, existingTargetBindings, connectionService,
                workspaceConnectionEnvironmentMapper.candidatesLookup(workspaceId, targetEnvironment)),
            warnings, changes, PromotionChangeHashes.destructiveChangesHash(changes));
    }

    @Override
    @PreAuthorize("hasPermission(@a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(#sourceId), 'Workspace', 'A2A_CREATE')")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        A2aServer source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        List<SourceProject> sourceProjects = sourceProjects(source);
        long workspaceId = workspaceId(sourceProjects);

        validatePromotable(sourceProjects);

        List<SourceBinding> sourceBindings = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            sourceBindings.addAll(projectDeploymentPromoter.collectSourceBindings(sourceProject.projectDeployment()));
        }

        Set<Long> sourceConnectionIds = PromotionConnectionScope.sourceConnectionIds(sourceBindings);

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(sourceConnectionIds, connectionMappings);

        Map<Long, Long> requestedMappings = workspaceConnectionEnvironmentMapper.validate(
            workspaceId, targetEnvironment, connectionMappings);
        Map<Long, Long> suggestedMappings = workspaceConnectionEnvironmentMapper.suggest(
            workspaceId, sourceConnectionIds, targetEnvironment);

        Optional<A2aServer> existingA2aServer = findTarget(source, targetEnvironment);
        List<PromotionChange> changes = predictChanges(sourceProjects, existingA2aServer.orElse(null));

        PromotionChangeHashes.checkNotStale(
            expectedDestructiveChangesHash, PromotionChangeHashes.destructiveChangesHash(changes));

        boolean created = existingA2aServer.isEmpty();
        A2aServer target = existingA2aServer.orElseGet(() -> createTargetServer(source, targetEnvironment));

        long targetId = Objects.requireNonNull(target.getId(), "id");

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId =
            created ? new LinkedHashMap<>() : targetProjects(target);
        Set<Long> unresolvedConnectionIds = new LinkedHashSet<>();

        for (SourceProject sourceProject : sourceProjects) {
            unresolvedConnectionIds.addAll(
                aiServerProjectPromoter.promoteProject(
                    sourceProjectView(sourceProject), targetId, targetProjectsByProjectId, requestedMappings,
                    suggestedMappings, aiServerProjectStore()));
        }

        for (Deque<TargetProject> staleTargetProjects : targetProjectsByProjectId.values()) {
            for (TargetProject staleTargetProject : staleTargetProjects) {
                a2aProjectFacade.deleteA2aProject(staleTargetProject.id());
            }
        }

        return new EnvironmentPromotionResult(
            targetId, created, getTargetUrl(targetId), List.copyOf(unresolvedConnectionIds));
    }

    @Nullable
    private String getTargetUrl(long targetId) {
        try {
            return publicUrl + "/api/automation/a2a/" + a2aServerFacade.getA2aServerSecretKey(targetId) +
                "/.well-known/agent-card.json";
        } catch (AccessDeniedException accessDeniedException) {
            return null;
        }
    }

    private List<PromotionChange> predictChanges(
        List<SourceProject> sourceProjects, @Nullable A2aServer targetA2aServer) {

        List<SourceProjectView> sourceProjectViews = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            sourceProjectViews.add(sourceProjectView(sourceProject));
        }

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId =
            targetA2aServer == null ? new LinkedHashMap<>() : targetProjects(targetA2aServer);

        return aiServerProjectPromoter.predictProjectChanges(
            sourceProjectViews, targetProjectsByProjectId, PROJECT_ASSET_TYPE, this::getProjectName,
            aiServerProjectStore());
    }

    private String getProjectName(long projectId) {
        Project project = projectService.getProject(projectId);

        return project.getName();
    }

    private void validatePromotable(List<SourceProject> sourceProjects) {
        for (SourceProject sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            projectDeploymentPromoter.validatePromotable(
                AiServerProjectPromoter.getProjectId(sourceProjectDeployment),
                sourceProjectDeployment.getProjectVersion());
        }
    }

    private A2aServer createTargetServer(A2aServer source, Environment targetEnvironment) {
        A2aServer target = new A2aServer(source.getName(), source.getDescription(), targetEnvironment);

        target.setEnabled(false);
        target.setAuthenticationRequired(source.isAuthenticationRequired());
        target.setUuid(source.getUuid());
        target.setWorkspaceId(source.getWorkspaceId());

        return a2aServerService.create(target);
    }

    private Optional<A2aServer> findTarget(A2aServer source, Environment targetEnvironment) {
        return a2aServerService.fetchA2aServer(Objects.requireNonNull(source.getUuid(), "uuid"), targetEnvironment);
    }

    private static void checkSourceEnvironment(
        long sourceId, Environment rowEnvironment, Environment sourceEnvironment) {

        if (rowEnvironment != sourceEnvironment) {
            throw new ConfigurationException(
                "A2A server id=%s is in %s, not in %s".formatted(sourceId, rowEnvironment, sourceEnvironment),
                EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH);
        }
    }

    private A2aServer loadSource(long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {
        A2aServer source = a2aServerService.getA2aServer(sourceId);

        checkSourceEnvironment(sourceId, source.getEnvironment(), sourceEnvironment);

        if (source.getEnvironment() == targetEnvironment) {
            throw new ConfigurationException(
                "A2A server id=%s is already in %s".formatted(sourceId, targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }

        return source;
    }

    private long workspaceId(List<SourceProject> sourceProjects) {
        if (sourceProjects.isEmpty()) {
            return 0L;
        }

        Project project = projectService.getProject(AiServerProjectPromoter.getProjectId(sourceProjects.getFirst()
            .projectDeployment()));

        return project.getWorkspaceId();
    }

    private SourceProjectView sourceProjectView(SourceProject sourceProject) {
        return new SourceProjectView(
            sourceProject.projectDeployment(), sourceParameters(sourceProject), () -> workflowIds(sourceProject));
    }

    private AiServerProjectStore aiServerProjectStore() {
        return new AiServerProjectStore() {

            @Override
            public TargetProject createTargetProject(
                long targetServerId, long projectId, int projectVersion, List<String> workflowIds) {

                A2aProject createdA2aProject =
                    a2aProjectFacade.createA2aProject(targetServerId, projectId, projectVersion, workflowIds);

                return new TargetProject(
                    Objects.requireNonNull(createdA2aProject.getId(), "id"),
                    getProjectDeployment(createdA2aProject));
            }

            @Override
            public List<Mapping> mappings(long aiServerProjectId) {
                return A2aServerPromotionContributor.this.mappings(aiServerProjectId);
            }

            @Override
            public long createMapping(long aiServerProjectId, long projectDeploymentWorkflowId) {
                return A2aServerPromotionContributor.this.createMapping(aiServerProjectId, projectDeploymentWorkflowId);
            }

            @Override
            public void deleteMapping(long mappingId) {
                a2aProjectWorkflowService.delete(mappingId);
            }

            @Override
            public void updateMappingParameters(long mappingId, Map<String, ?> parameters) {
                a2aProjectWorkflowService.updateParameters(mappingId, parameters);
            }
        };
    }

    private Map<Long, Deque<TargetProject>> targetProjects(A2aServer target) {
        List<TargetProject> targetProjects = new ArrayList<>();

        for (A2aProject a2aProject : sortedA2aProjects(Objects.requireNonNull(target.getId(), "id"))) {
            targetProjects.add(
                new TargetProject(
                    Objects.requireNonNull(a2aProject.getId(), "id"), getProjectDeployment(a2aProject)));
        }

        return AiServerProjectPromoter.groupByProjectId(targetProjects);
    }

    private List<SourceProject> sourceProjects(A2aServer source) {
        List<SourceProject> sourceProjects = new ArrayList<>();

        for (A2aProject a2aProject : sortedA2aProjects(Objects.requireNonNull(source.getId(), "id"))) {
            long a2aProjectId = Objects.requireNonNull(a2aProject.getId(), "id");

            sourceProjects.add(
                new SourceProject(
                    getProjectDeployment(a2aProject),
                    a2aProjectWorkflowService.getA2aProjectA2aProjectWorkflows(a2aProjectId)));
        }

        return sourceProjects;
    }

    private List<A2aProject> sortedA2aProjects(long a2aServerId) {
        List<A2aProject> a2aProjects = new ArrayList<>(a2aProjectService.getA2aServerA2aProjects(a2aServerId));

        a2aProjects.sort(Comparator.comparing(A2aProject::getId));

        return a2aProjects;
    }

    private List<String> workflowIds(SourceProject sourceProject) {
        Map<Long, String> workflowIdsByProjectDeploymentWorkflowId = new LinkedHashMap<>();

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                Objects.requireNonNull(sourceProject.projectDeployment()
                    .getId(), "id"));

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            workflowIdsByProjectDeploymentWorkflowId.put(
                projectDeploymentWorkflow.getId(), projectDeploymentWorkflow.getWorkflowId());
        }

        List<String> workflowIds = new ArrayList<>();

        for (A2aProjectWorkflow a2aProjectWorkflow : sourceProject.a2aProjectWorkflows()) {
            String workflowId =
                workflowIdsByProjectDeploymentWorkflowId.get(a2aProjectWorkflow.getProjectDeploymentWorkflowId());

            if (workflowId != null && !workflowIds.contains(workflowId)) {
                workflowIds.add(workflowId);
            }
        }

        return workflowIds;
    }

    private long createMapping(long a2aProjectId, long projectDeploymentWorkflowId) {
        A2aProjectWorkflow a2aProjectWorkflow =
            a2aProjectWorkflowService.create(a2aProjectId, projectDeploymentWorkflowId);

        return Objects.requireNonNull(a2aProjectWorkflow.getId(), "id");
    }

    private List<Mapping> mappings(long a2aProjectId) {
        List<Mapping> mappings = new ArrayList<>();

        for (A2aProjectWorkflow a2aProjectWorkflow : a2aProjectWorkflowService
            .getA2aProjectA2aProjectWorkflows(a2aProjectId)) {

            Long projectDeploymentWorkflowId = a2aProjectWorkflow.getProjectDeploymentWorkflowId();

            if (projectDeploymentWorkflowId != null) {
                mappings.add(
                    new Mapping(
                        Objects.requireNonNull(a2aProjectWorkflow.getId(), "id"), projectDeploymentWorkflowId,
                        a2aProjectWorkflow.getParameters()));
            }
        }

        return mappings;
    }

    private ProjectDeployment getProjectDeployment(A2aProject a2aProject) {
        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(a2aProject.getProjectDeploymentId(), "projectDeploymentId"));
    }

    private static Map<Long, Map<String, ?>> sourceParameters(SourceProject sourceProject) {
        Map<Long, Map<String, ?>> sourceParameters = new LinkedHashMap<>();

        for (A2aProjectWorkflow a2aProjectWorkflow : sourceProject.a2aProjectWorkflows()) {
            Long projectDeploymentWorkflowId = a2aProjectWorkflow.getProjectDeploymentWorkflowId();

            if (projectDeploymentWorkflowId != null) {
                sourceParameters.put(projectDeploymentWorkflowId, a2aProjectWorkflow.getParameters());
            }
        }

        return sourceParameters;
    }

    private record SourceProject(
        ProjectDeployment projectDeployment, List<A2aProjectWorkflow> a2aProjectWorkflows) {
    }
}
