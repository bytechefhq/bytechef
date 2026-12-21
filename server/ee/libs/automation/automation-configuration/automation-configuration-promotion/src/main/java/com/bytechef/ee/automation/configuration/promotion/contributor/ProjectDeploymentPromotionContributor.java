/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.contributor;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SyncResult;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectVersionDetails;
import com.bytechef.ee.automation.configuration.promotion.deployment.PromotionPreviews;
import com.bytechef.ee.automation.configuration.promotion.exception.ProjectDeploymentPromotionErrorType;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("projectDeploymentPromotionContributor")
@ConditionalOnEEVersion
public class ProjectDeploymentPromotionContributor implements EnvironmentPromotionContributor {

    public static final String RESOURCE_TYPE = "PROJECT_DEPLOYMENT";

    private static final String DATA_TABLE_RESOURCE_TYPE = "DATA_TABLE";
    private static final String KNOWLEDGE_BASE_RESOURCE_TYPE = "KNOWLEDGE_BASE";

    private final WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;
    private final ConnectionService connectionService;
    private final ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentPromoter projectDeploymentPromoter;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;
    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentPromotionContributor(
        WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper, ConnectionService connectionService,
        ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider,
        ProjectDeploymentFacade projectDeploymentFacade, ProjectDeploymentPromoter projectDeploymentPromoter,
        ProjectDeploymentService projectDeploymentService, ProjectService projectService,
        WorkspaceDataTableFacade workspaceDataTableFacade) {

        this.workspaceConnectionEnvironmentMapper = workspaceConnectionEnvironmentMapper;
        this.connectionService = connectionService;
        this.knowledgeBaseServiceProvider = knowledgeBaseServiceProvider;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentPromoter = projectDeploymentPromoter;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
        this.workspaceDataTableFacade = workspaceDataTableFacade;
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
    @PreAuthorize("hasPermission(@projectDeploymentPromotionAuthorizer.projectIdOfProjectDeployment(#sourceId), 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional(readOnly = true)
    public List<PromotionDependency> dependencies(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        ProjectDeployment source = loadSource(sourceId, sourceEnvironment, targetEnvironment);
        Project project = projectService.getProject(getProjectId(source));
        long workspaceId = project.getWorkspaceId();

        Map<String, PromotionDependency> dependencies = new LinkedHashMap<>();

        for (PromotionDependency dependency : dataTableDependencies(
            source, workspaceId, sourceEnvironment, targetEnvironment)) {

            dependencies.putIfAbsent(dependency.resourceType() + ":" + dependency.sourceId(), dependency);
        }

        for (PromotionDependency dependency : knowledgeBaseDependencies(
            source, workspaceId, sourceEnvironment, targetEnvironment)) {

            dependencies.putIfAbsent(dependency.resourceType() + ":" + dependency.sourceId(), dependency);
        }

        return List.copyOf(dependencies.values());
    }

    @Override
    @PreAuthorize("hasPermission(@projectDeploymentPromotionAuthorizer.projectIdOfProjectDeployment(#sourceId), 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        ProjectDeployment source = loadSource(sourceId, sourceEnvironment, targetEnvironment);
        long projectId = getProjectId(source);
        Project project = projectService.getProject(projectId);

        projectDeploymentPromoter.validatePromotable(projectId, source.getProjectVersion());

        Optional<ProjectDeployment> existingTarget = fetchTarget(source, targetEnvironment);
        List<PromotionChange> changes = predictChanges(source, existingTarget.orElse(null), project.getName());
        List<SourceBinding> sourceBindings = projectDeploymentPromoter.collectSourceBindings(source);

        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();
        List<String> warnings = new ArrayList<>();

        if (existingTarget.isPresent()) {
            ProjectDeployment target = existingTarget.get();

            existingTargetConnectionMap = projectDeploymentPromoter.existingTargetConnectionMap(source, target);
        } else {
            warnings.add("The promoted deployment is created disabled; enable it after reviewing its connections.");
        }

        Map<Long, Long> suggestedMappings = workspaceConnectionEnvironmentMapper.suggest(
            project.getWorkspaceId(), PromotionConnectionScope.sourceConnectionIds(sourceBindings), targetEnvironment);

        warnings.addAll(
            projectDeploymentPromoter.predictMissingConnectionWarnings(
                source, existingTarget.orElse(null), existingTargetConnectionMap, suggestedMappings));
        warnings.addAll(
            dataTableWarnings(source, project.getWorkspaceId(), sourceEnvironment, targetEnvironment));
        warnings.addAll(
            knowledgeBaseWarnings(source, project.getWorkspaceId(), sourceEnvironment, targetEnvironment));

        return new EnvironmentPromotionPreview(
            RESOURCE_TYPE, sourceId, source.getEnvironment(), targetEnvironment,
            existingTarget.map(ProjectDeployment::getId)
                .orElse(null),
            existingTarget.map(ProjectDeployment::getName)
                .orElse(null),
            PromotionPreviews.connectionMappings(
                sourceBindings, existingTargetConnectionMap, connectionService,
                workspaceConnectionEnvironmentMapper.candidatesLookup(project.getWorkspaceId(), targetEnvironment)),
            warnings, changes, PromotionChangeHashes.destructiveChangesHash(changes));
    }

    @Override
    @PreAuthorize("hasPermission(@projectDeploymentPromotionAuthorizer.projectIdOfProjectDeployment(#sourceId), 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        ProjectDeployment source = loadSource(sourceId, sourceEnvironment, targetEnvironment);
        long projectId = getProjectId(source);
        Project project = projectService.getProject(projectId);

        long workspaceId = project.getWorkspaceId();

        projectDeploymentPromoter.validatePromotable(projectId, source.getProjectVersion());

        List<SourceBinding> sourceBindings = projectDeploymentPromoter.collectSourceBindings(source);
        Set<Long> sourceConnectionIds = PromotionConnectionScope.sourceConnectionIds(sourceBindings);

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(sourceConnectionIds, connectionMappings);

        Map<Long, Long> requestedMappings = workspaceConnectionEnvironmentMapper.validate(
            workspaceId, targetEnvironment, connectionMappings);
        Map<Long, Long> suggestedMappings = workspaceConnectionEnvironmentMapper.suggest(
            workspaceId, sourceConnectionIds, targetEnvironment);

        Optional<ProjectDeployment> existingTarget = fetchTarget(source, targetEnvironment);
        List<PromotionChange> changes = predictChanges(source, existingTarget.orElse(null), project.getName());

        PromotionChangeHashes.checkNotStale(
            expectedDestructiveChangesHash, PromotionChangeHashes.destructiveChangesHash(changes));

        boolean created = existingTarget.isEmpty();
        ExistingTargetConnectionMap existingTargetConnectionMap = existingTarget
            .map(target -> projectDeploymentPromoter.existingTargetConnectionMap(source, target))
            .orElseGet(ExistingTargetConnectionMap::new);
        ProjectDeployment target =
            existingTarget.orElseGet(() -> createTarget(source, projectId, targetEnvironment));

        SyncResult syncResult = projectDeploymentPromoter.sync(
            source, target, requestedMappings, existingTargetConnectionMap, suggestedMappings, created);

        long targetId = Objects.requireNonNull(target.getId(), "id");

        return new EnvironmentPromotionResult(
            targetId, created, null, syncResult.unresolvedConnectionIds(), syncResult.warnings());
    }

    @Override
    @PreAuthorize("hasPermission(@projectDeploymentPromotionAuthorizer.projectIdOfProjectDeployment(#sourceId), 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional(readOnly = true)
    public List<PromotionLinkCandidate> linkCandidates(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        ProjectDeployment source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        if (fetchTarget(source, targetEnvironment).isPresent()) {
            return List.of();
        }

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(
            getProjectId(source));

        return projectDeployments.stream()
            .filter(projectDeployment -> projectDeployment.getEnvironment() == targetEnvironment)
            .filter(projectDeployment -> Objects.equals(projectDeployment.getName(), source.getName()))
            .filter(projectDeployment -> owningSurfaceName(
                Objects.requireNonNull(projectDeployment.getId(), "id")) == null)
            .map(projectDeployment -> new PromotionLinkCandidate(
                Objects.requireNonNull(projectDeployment.getId(), "id"), projectDeployment.getName()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(@projectDeploymentPromotionAuthorizer.projectIdOfProjectDeployment(#sourceId), 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional
    public void link(long sourceId, Environment sourceEnvironment, long targetId) {
        ProjectDeployment target = projectDeploymentService.getProjectDeployment(targetId);
        Environment targetEnvironment = target.getEnvironment();

        ProjectDeployment source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        if (!Objects.equals(target.getProjectId(), source.getProjectId())) {
            throw new ConfigurationException(
                "Project deployment id=%s is not a deployment of the project of project deployment id=%s".formatted(
                    targetId, sourceId),
                EnvironmentPromotionErrorType.LINK_TARGET_INVALID);
        }

        Optional<ProjectDeployment> existingTarget = fetchTarget(source, targetEnvironment);

        if (existingTarget.isPresent()) {
            throw new ConfigurationException(
                "Project deployment id=%s is already linked to project deployment id=%s in %s".formatted(
                    sourceId, existingTarget.get()
                        .getId(),
                    PromotionEnvironmentUtils.displayName(targetEnvironment)),
                EnvironmentPromotionErrorType.LINK_TARGET_INVALID);
        }

        checkNotSynthetic(target);

        projectDeploymentService.updateUuid(targetId, Objects.requireNonNull(source.getUuid(), "uuid"));
    }

    private List<PromotionChange> predictChanges(
        ProjectDeployment source, @Nullable ProjectDeployment target, String projectName) {

        List<PromotionChange> changes = new ArrayList<>();

        if (target != null && target.getProjectVersion() != source.getProjectVersion()) {
            changes.add(
                new PromotionChange(
                    Kind.UPDATE, RESOURCE_TYPE, String.valueOf(target.getUuid()), null, projectName,
                    ProjectVersionDetails.versionMove(target.getProjectVersion(), source.getProjectVersion()),
                    false));
        }

        changes.addAll(projectDeploymentPromoter.predictWorkflowChanges(source, target, projectName));

        return changes;
    }

    private List<PromotionDependency> dataTableDependencies(
        ProjectDeployment source, long workspaceId, Environment sourceEnvironment, Environment targetEnvironment) {

        List<String> dataTableNames = projectDeploymentPromoter.collectDataTableNames(source);

        if (dataTableNames.isEmpty()) {
            return List.of();
        }

        Map<String, DataTableInfo> sourceDataTables = dataTablesByLowerCaseName(workspaceId, sourceEnvironment);
        Map<String, DataTableInfo> targetDataTables = dataTablesByLowerCaseName(workspaceId, targetEnvironment);
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        List<PromotionDependency> dependencies = new ArrayList<>();

        for (String dataTableName : dataTableNames) {
            String lowerCaseName = dataTableName.toLowerCase(Locale.ROOT);
            DataTableInfo sourceDataTable = sourceDataTables.get(lowerCaseName);

            if (sourceDataTable == null) {
                continue;
            }

            String missingInTargetWarning = null;

            if (!targetDataTables.containsKey(lowerCaseName)) {
                missingInTargetWarning = missingDataTableWarning(sourceDataTable.name(), environmentName);
            }

            dependencies.add(
                new PromotionDependency(
                    DATA_TABLE_RESOURCE_TYPE, sourceDataTable.id(), sourceDataTable.name(), missingInTargetWarning));
        }

        return dependencies;
    }

    private Map<String, DataTableInfo> dataTablesByLowerCaseName(long workspaceId, Environment environment) {
        Map<String, DataTableInfo> dataTables = new HashMap<>();

        for (DataTableInfo dataTableInfo : workspaceDataTableFacade.listTables(workspaceId, environment.ordinal())) {
            String dataTableName = dataTableInfo.name();

            dataTables.putIfAbsent(dataTableName.toLowerCase(Locale.ROOT), dataTableInfo);
        }

        return dataTables;
    }

    private List<String> dataTableWarnings(
        ProjectDeployment source, long workspaceId, Environment sourceEnvironment, Environment targetEnvironment) {

        List<String> dataTableNames = projectDeploymentPromoter.collectDataTableNames(source);

        if (dataTableNames.isEmpty()) {
            return List.of();
        }

        Map<String, DataTableInfo> sourceDataTables = dataTablesByLowerCaseName(workspaceId, sourceEnvironment);
        Map<String, DataTableInfo> targetDataTables = dataTablesByLowerCaseName(workspaceId, targetEnvironment);
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        List<String> warnings = new ArrayList<>();

        for (String dataTableName : dataTableNames) {
            String lowerCaseName = dataTableName.toLowerCase(Locale.ROOT);

            if (!sourceDataTables.containsKey(lowerCaseName) && !targetDataTables.containsKey(lowerCaseName)) {
                warnings.add(missingDataTableWarning(dataTableName, environmentName));
            }
        }

        return warnings;
    }

    private List<PromotionDependency> knowledgeBaseDependencies(
        ProjectDeployment source, long workspaceId, Environment sourceEnvironment, Environment targetEnvironment) {

        KnowledgeBaseService knowledgeBaseService = knowledgeBaseServiceProvider.getIfAvailable();

        if (knowledgeBaseService == null) {
            return List.of();
        }

        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        List<PromotionDependency> dependencies = new ArrayList<>();

        for (String knowledgeBaseName : knowledgeBaseNames(knowledgeBaseService, source, workspaceId)) {
            Optional<KnowledgeBase> sourceKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, sourceEnvironment.ordinal());

            if (sourceKnowledgeBase.isEmpty()) {
                continue;
            }

            KnowledgeBase knowledgeBase = sourceKnowledgeBase.get();
            Optional<KnowledgeBase> targetKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, targetEnvironment.ordinal());
            String missingInTargetWarning = null;

            if (targetKnowledgeBase.isEmpty()) {
                missingInTargetWarning = missingKnowledgeBaseWarning(knowledgeBaseName, environmentName);
            }

            dependencies.add(
                new PromotionDependency(
                    KNOWLEDGE_BASE_RESOURCE_TYPE, Objects.requireNonNull(knowledgeBase.getId(), "id"),
                    knowledgeBaseName, missingInTargetWarning));
        }

        return dependencies;
    }

    private Set<String> knowledgeBaseNames(
        KnowledgeBaseService knowledgeBaseService, ProjectDeployment source, long workspaceId) {

        Set<String> knowledgeBaseNames = new LinkedHashSet<>(
            projectDeploymentPromoter.collectKnowledgeBaseNames(source));
        List<Long> knowledgeBaseIds = projectDeploymentPromoter.collectKnowledgeBaseIds(source);

        if (!knowledgeBaseIds.isEmpty()) {
            for (KnowledgeBase knowledgeBase : knowledgeBaseService.getKnowledgeBases(knowledgeBaseIds)) {
                if (Objects.equals(knowledgeBase.getWorkspaceId(), workspaceId)) {
                    knowledgeBaseNames.add(knowledgeBase.getName());
                }
            }
        }

        return knowledgeBaseNames;
    }

    private List<String> knowledgeBaseWarnings(
        ProjectDeployment source, long workspaceId, Environment sourceEnvironment, Environment targetEnvironment) {

        KnowledgeBaseService knowledgeBaseService = knowledgeBaseServiceProvider.getIfAvailable();

        if (knowledgeBaseService == null) {
            return List.of();
        }

        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        List<String> warnings = new ArrayList<>();

        for (String knowledgeBaseName : knowledgeBaseNames(knowledgeBaseService, source, workspaceId)) {
            Optional<KnowledgeBase> sourceKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, sourceEnvironment.ordinal());

            if (sourceKnowledgeBase.isPresent()) {
                continue;
            }

            Optional<KnowledgeBase> targetKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, targetEnvironment.ordinal());

            if (targetKnowledgeBase.isEmpty()) {
                warnings.add(missingKnowledgeBaseWarning(knowledgeBaseName, environmentName));
            }
        }

        return warnings;
    }

    private static String missingDataTableWarning(String dataTableName, String environmentName) {
        return "Data table \"%s\" does not exist in %s; promote it before enabling this deployment."
            .formatted(dataTableName, environmentName);
    }

    private static String missingKnowledgeBaseWarning(String knowledgeBaseName, String environmentName) {
        return "Knowledge base \"%s\" does not exist in %s; promote it before enabling this deployment."
            .formatted(knowledgeBaseName, environmentName);
    }

    private ProjectDeployment createTarget(ProjectDeployment source, long projectId, Environment targetEnvironment) {
        ProjectDeployment target = new ProjectDeployment();

        target.setDescription(source.getDescription());
        target.setEnabled(false);
        target.setEnvironment(targetEnvironment);
        target.setName(source.getName());
        target.setProjectId(projectId);
        target.setProjectVersion(source.getProjectVersion());
        target.setUuid(source.getUuid());

        long targetId = projectDeploymentFacade.createProjectDeployment(target, List.of(), List.of());

        return projectDeploymentService.getProjectDeployment(targetId);
    }

    private Optional<ProjectDeployment> fetchTarget(ProjectDeployment source, Environment targetEnvironment) {
        return projectDeploymentService.fetchProjectDeployment(
            Objects.requireNonNull(source.getUuid(), "uuid"), targetEnvironment);
    }

    private static void checkSourceEnvironment(
        long sourceId, Environment rowEnvironment, Environment sourceEnvironment) {

        if (rowEnvironment != sourceEnvironment) {
            throw new ConfigurationException(
                "Project deployment id=%s is in %s, not in %s".formatted(sourceId, rowEnvironment, sourceEnvironment),
                EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH);
        }
    }

    private ProjectDeployment loadSource(long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {
        ProjectDeployment source = projectDeploymentService.getProjectDeployment(sourceId);

        checkSourceEnvironment(sourceId, source.getEnvironment(), sourceEnvironment);

        checkNotSynthetic(source);

        if (source.getEnvironment() == targetEnvironment) {
            throw new ConfigurationException(
                "Project deployment id=%s is already in %s".formatted(sourceId, targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }

        return source;
    }

    private void checkNotSynthetic(ProjectDeployment source) {
        String owningSurface = owningSurfaceName(Objects.requireNonNull(source.getId(), "id"));

        if (owningSurface != null) {
            throw new ConfigurationException(
                "Project deployment id=%s backs an %s; promote the %s itself instead".formatted(
                    source.getId(), owningSurface, owningSurface),
                ProjectDeploymentPromotionErrorType.SYNTHETIC_DEPLOYMENT_NOT_PROMOTABLE);
        }
    }

    @Nullable
    private String owningSurfaceName(long projectDeploymentId) {
        if (isOwnedBy(projectDeploymentId, ProjectDeploymentOwner.API_COLLECTION)) {
            return "API collection";
        }

        if (isOwnedBy(projectDeploymentId, ProjectDeploymentOwner.MCP_SERVER)) {
            return "MCP server";
        }

        if (isOwnedBy(projectDeploymentId, ProjectDeploymentOwner.A2A_SERVER)) {
            return "A2A server";
        }

        return null;
    }

    private boolean isOwnedBy(long projectDeploymentId, ProjectDeploymentOwner projectDeploymentOwner) {
        Set<Long> ownedProjectDeploymentIds = projectDeploymentFacade.getOwnedProjectDeploymentIds(
            List.of(projectDeploymentId), projectDeploymentOwner);

        return ownedProjectDeploymentIds.contains(projectDeploymentId);
    }

    private static long getProjectId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getProjectId(), "projectId");
    }
}
