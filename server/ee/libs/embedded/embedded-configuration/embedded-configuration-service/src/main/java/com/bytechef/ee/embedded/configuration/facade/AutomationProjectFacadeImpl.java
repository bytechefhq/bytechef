/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreator;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.audit.AutomationProjectAuditEvents;
import com.bytechef.ee.embedded.configuration.audit.WorkflowAuditEvents;
import com.bytechef.ee.embedded.configuration.domain.AutomationProject;
import com.bytechef.ee.embedded.configuration.domain.AutomationProjectConfiguration;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCategoryDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationReleaseDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectTagDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectVersionDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectVersionWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowNotCopyableException;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserProjectWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationService;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.util.InternalOnlyInputUtils;
import com.bytechef.ee.embedded.configuration.util.ToolOnlyWorkflowUtils;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowInput;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AutomationProjectFacadeImpl implements AutomationProjectFacade {
    private static final String DEVELOPMENT = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";
    private static final String PERMISSION_EXPRESSION_UNSET =
        "#permissionExpression == null or #permissionExpression.isBlank()";

    private static final String DEFAULT_DEFINITION = """
        {
            "label": "New Workflow",
            "description": "",
            "inputs": [],
            "triggers": [],
            "tasks": []
        }
        """;

    private final AutomationProjectConfigurationResolver automationProjectConfigurationResolver;
    private final AutomationProjectConfigurationService automationProjectConfigurationService;
    private final AutomationProjectService automationProjectService;
    private final CategoryService categoryService;
    private final ConnectedUserReferenceDeploymentManager connectedUserReferenceDeploymentManager;
    private final ConnectedUserReferenceRolloutManager connectedUserReferenceRolloutManager;
    private final ConnectedUserService connectedUserService;
    private final EmbeddedPermissionEvaluator embeddedPermissionEvaluator;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationService integrationService;
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade;
    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final ProjectService projectService;
    private final ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;
    private final ProjectWorkflowCreator projectWorkflowCreator;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final ProjectWorkflowService projectWorkflowService;
    private final TagService tagService;
    private final WorkflowComponentResolver workflowComponentResolver;
    private final WorkflowNodeTestOutputService workflowNodeTestOutputService;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final List<WorkflowUpdateGuard> workflowUpdateGuards;

    @SuppressFBWarnings("EI")
    public AutomationProjectFacadeImpl(
        AutomationProjectConfigurationResolver automationProjectConfigurationResolver,
        AutomationProjectConfigurationService automationProjectConfigurationService,
        AutomationProjectService automationProjectService, CategoryService categoryService,
        ConnectedUserReferenceDeploymentManager connectedUserReferenceDeploymentManager,
        ConnectedUserReferenceRolloutManager connectedUserReferenceRolloutManager,
        ConnectedUserService connectedUserService, EmbeddedPermissionEvaluator embeddedPermissionEvaluator,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationService integrationService, ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        ProjectCodeWorkflowService projectCodeWorkflowService,
        ProjectService projectService, ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade,
        ProjectWorkflowCreator projectWorkflowCreator, ProjectWorkflowFacade projectWorkflowFacade,
        ProjectWorkflowService projectWorkflowService,
        TagService tagService, WorkflowComponentResolver workflowComponentResolver,
        WorkflowNodeTestOutputService workflowNodeTestOutputService, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners, List<WorkflowUpdateGuard> workflowUpdateGuards) {

        this.automationProjectConfigurationResolver = automationProjectConfigurationResolver;
        this.automationProjectConfigurationService = automationProjectConfigurationService;
        this.automationProjectService = automationProjectService;
        this.categoryService = categoryService;
        this.connectedUserReferenceDeploymentManager = connectedUserReferenceDeploymentManager;
        this.connectedUserReferenceRolloutManager = connectedUserReferenceRolloutManager;
        this.connectedUserService = connectedUserService;
        this.embeddedPermissionEvaluator = embeddedPermissionEvaluator;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationService = integrationService;
        this.projectCodeWorkflowFacade = projectCodeWorkflowFacade;
        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.projectService = projectService;
        this.projectVersionWorkflowChangeFacade = projectVersionWorkflowChangeFacade;
        this.projectWorkflowCreator = projectWorkflowCreator;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.projectWorkflowService = projectWorkflowService;
        this.tagService = tagService;
        this.workflowComponentResolver = workflowComponentResolver;
        this.workflowNodeTestOutputService = workflowNodeTestOutputService;
        this.workflowService = workflowService;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowUpdateGuards = workflowUpdateGuards;
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('INTEGRATION_CREATE') and (" + PERMISSION_EXPRESSION_UNSET
        + " or hasEmbeddedScope('INTEGRATION_SETTINGS'))")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_CREATED, data = {
        @AuditData(key = "projectId", value = "#result"),
        @AuditData(key = "name", value = "#name"),
        @AuditData(key = "category", value = "#category"),
        @AuditData(key = "permissionExpression", value = "#permissionExpression")
    })
    public long createProject(
        String name, String description, String category, List<String> tags, String permissionExpression) {
        Project project = new Project();

        project.setName(name);
        project.setDescription(description);
        project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);
        project.setCategoryId(resolveCategory(category));
        project.setTagIds(resolveTags(tags));

        project = projectService.create(project);

        automationProjectService.create(
            project.getId(), normalizePermissionExpression(permissionExpression));

        return project.getId();
    }

    @Override
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'AutomationProject', 'WORKFLOW_CREATE', "
        + DEVELOPMENT + ") and (" + PERMISSION_EXPRESSION_UNSET
        + " or hasPermission(#projectId, 'AutomationProject', 'INTEGRATION_SETTINGS'))")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_CREATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "workflowUuid", value = "#result"),
        @AuditData(key = "permissionExpression", value = "#permissionExpression")
    })
    public String createProjectWorkflow(long projectId, String definition, String permissionExpression) {
        getProjectOfAutomationProject(projectId);

        ProjectWorkflow projectWorkflow = projectWorkflowCreator.addWorkflow(
            projectId, StringUtils.isEmpty(definition) ? DEFAULT_DEFINITION : definition);

        String normalized = normalizePermissionExpression(permissionExpression);

        if (normalized != null) {
            automationProjectService.updateWorkflowPermissionExpression(
                projectId, projectWorkflow.getUuid(), normalized);
        }

        return projectWorkflow.getUuidAsString();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'INTEGRATION_DELETE')")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_DELETED, data = {
        @AuditData(key = "projectId", value = "#projectId")
    })
    public void deleteProject(long projectId) {
        getProjectOfAutomationProject(projectId);

        connectedUserReferenceRolloutManager.deleteReferenceDeployments(projectId);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId);

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
                workflowPreDeleteListener.onWorkflowPreDelete(projectWorkflow.getWorkflowId());
            }
        }

        projectWorkflowService.delete(
            projectWorkflows.stream()
                .map(ProjectWorkflow::getId)
                .toList());

        workflowService.delete(
            projectWorkflows.stream()
                .map(ProjectWorkflow::getWorkflowId)
                .toList());

        workflowTestConfigurationService.delete(
            projectWorkflows.stream()
                .map(ProjectWorkflow::getWorkflowId)
                .toList());

        automationProjectService.delete(projectId);

        projectService.delete(projectId);
    }

    @Override
    @PreAuthorize("hasResourceScopeInEnvironment(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'WORKFLOW_DELETE', " + DEVELOPMENT + ")")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_DELETED, data = {
        @AuditData(key = "workflowUuid", value = "#workflowUuid")
    })
    public void deleteProjectWorkflow(String workflowUuid) {
        String lastWorkflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow lastProjectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(lastWorkflowId);

        Project project = getProjectOfAutomationProject(lastProjectWorkflow.getProjectId());

        if (projectCodeWorkflowService.fetchProjectCodeWorkflow(project.getId())
            .isPresent()) {

            throw new ConfigurationException(
                "A workflow of a code project cannot be deleted here; remove it from the source instead",
                CodeWorkflowErrorType.CODE_PROJECT_WORKFLOW_NOT_DELETABLE);
        }

        projectWorkflowService.fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .ifPresent(draftProjectWorkflow -> projectWorkflowFacade.deleteWorkflow(
                draftProjectWorkflow.getWorkflowId()));
    }

    @Override
    @PreAuthorize("hasResourceScopeInEnvironment(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'WORKFLOW_CREATE', " + DEVELOPMENT + ")")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_DUPLICATED, data = {
        @AuditData(key = "sourceWorkflowUuid", value = "#workflowUuid"),
        @AuditData(key = "workflowUuid", value = "#result")
    })
    public String duplicateProjectWorkflow(String workflowUuid) {
        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow sourceProjectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        long projectId = sourceProjectWorkflow.getProjectId();

        getProjectOfAutomationProject(projectId);

        Workflow sourceWorkflow = workflowService.getWorkflow(workflowId);

        String sourceDefinition = sourceWorkflow.getDefinition();

        Map<String, Object> definitionMap = JsonUtils.read(sourceDefinition, new TypeReference<>() {});

        definitionMap.compute("label", (k, label) -> (label == null ? "Workflow" : label.toString()) + " (Copy)");

        String newDefinition = JsonUtils.writeWithDefaultPrettyPrinter(definitionMap);

        ProjectWorkflow newProjectWorkflow = projectWorkflowCreator.addWorkflow(projectId, newDefinition);

        workflowTestConfigurationService.copyWorkflowTestConfigurations(
            workflowId, newProjectWorkflow.getWorkflowId());

        copyWorkflowTemplateSettings(
            projectId, sourceProjectWorkflow.getUuid(), projectId, newProjectWorkflow.getUuid());

        return newProjectWorkflow.getUuidAsString();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW') "
        + "and hasEmbeddedScope('INTEGRATION_CREATE')")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_DUPLICATED, data = {
        @AuditData(key = "sourceProjectId", value = "#projectId"),
        @AuditData(key = "projectId", value = "#result")
    })
    public long duplicateProject(long projectId) {
        Project sourceProject = getProjectOfAutomationProject(projectId);

        if (projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId)
            .isPresent()) {

            throw new ConfigurationException(
                "A code project cannot be duplicated", CodeWorkflowErrorType.CODE_PROJECT_NOT_DUPLICABLE);
        }

        Project newProject = new Project();

        newProject.setName(sourceProject.getName() + " (Copy)");
        newProject.setDescription(sourceProject.getDescription());
        newProject.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);
        newProject.setCategoryId(sourceProject.getCategoryId());
        newProject.setTagIds(sourceProject.getTagIds());

        newProject = projectService.create(newProject);

        AutomationProject sourceAutomationProject =
            automationProjectService.getAutomationProject(projectId);

        automationProjectService.create(
            newProject.getId(), sourceAutomationProject.getPermissionExpression());

        List<ProjectWorkflow> sourceProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            sourceProject.getId(), sourceProject.getLastProjectVersion());

        for (ProjectWorkflow sourceProjectWorkflow : sourceProjectWorkflows) {
            Workflow sourceWorkflow = workflowService.getWorkflow(sourceProjectWorkflow.getWorkflowId());

            ProjectWorkflow newProjectWorkflow = projectWorkflowCreator.addWorkflow(
                newProject.getId(), sourceWorkflow.getDefinition());

            copyWorkflowTemplateSettings(
                projectId, sourceProjectWorkflow.getUuid(), newProject.getId(), newProjectWorkflow.getUuid());
        }

        return newProject.getId();
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public Optional<Long> fetchProjectIdByName(String name) {
        List<Long> projectIds = automationProjectService.getAutomationProjects()
            .stream()
            .map(AutomationProject::getProjectId)
            .toList();

        if (projectIds.isEmpty()) {
            return Optional.empty();
        }

        return projectService.getProjects(projectIds)
            .stream()
            .filter(project -> Objects.equals(project.getName(), name))
            .map(Project::getId)
            .findFirst();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW')")
    public List<AutomationProjectVersionDTO> getProjectVersions(long projectId) {
        Project project = getProjectOfAutomationProject(projectId);

        return project.getProjectVersions()
            .stream()
            .sorted(Comparator.comparingInt(ProjectVersion::getVersion)
                .reversed())
            .map(projectVersion -> new AutomationProjectVersionDTO(
                projectVersion.getVersion(),
                projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED ? "PUBLISHED" : "DRAFT",
                Objects.toString(projectVersion.getPublishedDate(), null), projectVersion.getDescription()))
            .toList();
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    public long getProjectWorkflowProjectId(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        Project project = getProjectOfAutomationProject(projectWorkflow.getProjectId());

        return project.getId();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW')")
    public VersionWorkflowChange getProjectVersionWorkflowChange(
        long projectId, int projectVersion, String workflowUuid) {

        getProjectOfAutomationProject(projectId);

        return projectVersionWorkflowChangeFacade.getVersionWorkflowChange(projectId, projectVersion, workflowUuid);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW')")
    public VersionWorkflowChanges getProjectVersionWorkflowChanges(long projectId, int projectVersion) {
        getProjectOfAutomationProject(projectId);

        return projectVersionWorkflowChangeFacade.getVersionWorkflowChanges(projectId, projectVersion);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW')")
    public List<AutomationProjectVersionWorkflowDTO> getProjectVersionWorkflows(long projectId, int projectVersion) {
        getProjectOfAutomationProject(projectId);

        return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .map(projectWorkflow -> {
                Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                return new AutomationProjectVersionWorkflowDTO(projectWorkflow.getUuidAsString(), workflow.getLabel());
            })
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_VIEW')")
    public AutomationProjectDTO getProject(long projectId) {
        Project project = getProjectOfAutomationProject(projectId);

        List<AutomationProjectConfiguration> configurations =
            automationProjectConfigurationService.getConfigurations(projectId);
        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        return toDTO(
            project, automationProjectService.getAutomationProject(projectId), codeWorkflowProjectIds,
            configurations.size());
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public List<AutomationProjectDTO> getProjects() {
        return getProjectsWithConfigurationCounts(null);
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public List<AutomationProjectDTO> getProjects(long environmentId) {
        return getProjectsWithConfigurationCounts(environmentId);
    }

    private List<AutomationProjectDTO> getProjectsWithConfigurationCounts(@Nullable Long environmentId) {
        Map<Long, AutomationProject> automationProjects = getAutomationProjects();
        Map<Long, Long> configurationCounts =
            getConfigurationCounts(automationProjects.keySet(), environmentId);
        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        return getAutomationProjectProjects(automationProjects.keySet())
            .stream()
            .map(project -> toDTO(
                project, automationProjects.get(project.getId()), codeWorkflowProjectIds,
                Math.toIntExact(configurationCounts.getOrDefault(project.getId(), 0L))))
            .toList();
    }

    @Override
    public List<AutomationProjectDTO> getPublishedProjects() {
        Map<Long, AutomationProject> automationProjects = getAutomationProjects();
        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        return getAutomationProjectProjects(automationProjects.keySet())
            .stream()
            .map(project -> toPublishedDTO(
                project, automationProjects.get(project.getId()), codeWorkflowProjectIds))
            .toList();
    }

    @Override
    public List<AutomationProjectDTO> getPublishedProjects(String externalUserId, Environment environment) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        Map<String, Long> integrationIdsByComponentName = getIntegrationIdsByComponentName(environment, connectedUser);

        Map<Long, AutomationProject> automationProjects = getAutomationProjects();

        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        List<AutomationProjectDTO> projects = new ArrayList<>();

        for (Project project : getAutomationProjectProjects(automationProjects.keySet())) {
            Optional<AutomationProjectConfiguration> configurationOptional =
                automationProjectConfigurationResolver.resolve(connectedUser, project.getId());

            if (configurationOptional.isEmpty() || !configurationOptional.get()
                .isEnabled()) {

                continue;
            }

            AutomationProjectConfiguration configuration = configurationOptional.get();

            AutomationProjectDTO projectDTO = toPublishedDTO(
                project, automationProjects.get(project.getId()), configuration.getProjectVersion(),
                configuration.isAutomationHubVisible(),
                projectWorkflow -> automationProjectConfigurationService.isWorkflowEnabled(
                    configuration, projectWorkflow.getUuid()),
                codeWorkflowProjectIds);

            if (embeddedPermissionEvaluator.evaluate(projectDTO.permissionExpression(), connectedUser)) {
                projects.add(
                    filterWorkflowTemplates(projectDTO, connectedUser, integrationIdsByComponentName, configuration));
            }
        }

        return projects;
    }

    @Override
    public List<AutomationProjectConfigurationReleaseDTO> getPublishedProjectConfigurations(
        String externalUserId, Environment environment) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        Map<String, Long> integrationIdsByComponentName = getIntegrationIdsByComponentName(environment, connectedUser);

        Map<Long, AutomationProject> automationProjects = getAutomationProjects();
        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        List<AutomationProjectConfigurationReleaseDTO> releases = new ArrayList<>();

        for (Project project : getAutomationProjectProjects(automationProjects.keySet())) {
            AutomationProject automationProject = automationProjects.get(project.getId());

            if (!embeddedPermissionEvaluator.evaluate(
                automationProject.getPermissionExpression(), connectedUser)) {

                continue;
            }

            List<AutomationProjectConfiguration> configurations =
                automationProjectConfigurationService.getConfigurations(
                    project.getId(), connectedUser.getEnvironmentId());

            for (AutomationProjectConfiguration configuration : configurations) {
                if (!configuration.isEnabled()) {
                    continue;
                }

                AutomationProjectDTO projectDTO = toPublishedDTO(
                    project, automationProject, configuration.getProjectVersion(),
                    configuration.isAutomationHubVisible(),
                    projectWorkflow -> automationProjectConfigurationService.isWorkflowEnabled(
                        configuration, projectWorkflow.getUuid()),
                    codeWorkflowProjectIds);

                releases.add(
                    new AutomationProjectConfigurationReleaseDTO(
                        configuration.getId(), configuration.getName(),
                        filterWorkflowTemplates(
                            projectDTO, connectedUser, integrationIdsByComponentName, configuration)));
            }
        }

        return releases;
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_EDIT') "
        + "and hasPermission(#projectId, 'AutomationProject', 'INTEGRATION_PUBLISH')")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_PUBLISHED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectVersion", value = "#result")
    })
    public int publishProject(long projectId, @Nullable String description) {
        Project project = getProjectOfAutomationProject(projectId);

        int oldProjectVersion = project.getLastProjectVersion();

        Optional<ProjectCodeWorkflow> latestProjectCodeWorkflow =
            projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId);

        if (latestProjectCodeWorkflow.isPresent()
            && latestProjectCodeWorkflow.get()
                .getProjectVersion() != oldProjectVersion) {

            throw new ConfigurationException(
                "The code project has no draft source to publish; edit or upload it first",
                CodeWorkflowErrorType.CODE_WORKFLOW_DRAFT_EMPTY);
        }

        List<ProjectWorkflow> oldProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            project.getId(), oldProjectVersion);

        int newProjectVersion = projectService.publishProject(project.getId(), description, false);

        for (ProjectWorkflow oldProjectWorkflow : oldProjectWorkflows) {
            String oldWorkflowId = oldProjectWorkflow.getWorkflowId();

            Workflow duplicatedWorkflow = workflowService.duplicateWorkflowPreservingAudit(oldWorkflowId);

            oldProjectWorkflow.setProjectVersion(newProjectVersion);
            oldProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.publishWorkflow(
                project.getId(), oldProjectVersion, oldWorkflowId, oldProjectWorkflow);

            workflowTestConfigurationService.updateWorkflowId(oldWorkflowId, duplicatedWorkflow.getId());
            workflowNodeTestOutputService.updateWorkflowId(oldWorkflowId, duplicatedWorkflow.getId());
        }

        return newProjectVersion;
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'WORKFLOW_EDIT')")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_VERSION_RESTORED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectVersion", value = "#projectVersion")
    })
    public void restoreProjectVersion(long projectId, int projectVersion) {
        Project project = getProjectOfAutomationProject(projectId);

        projectService.getPublishedProjectVersion(projectId, projectVersion);

        Optional<ProjectCodeWorkflow> projectCodeWorkflow = projectCodeWorkflowService.fetchProjectCodeWorkflow(
            projectId);

        if (projectCodeWorkflow.isPresent()) {
            projectCodeWorkflowFacade.restoreCodeWorkflowSource(projectId, projectVersion);

            return;
        }

        int draftProjectVersion = project.getLastProjectVersion();

        Map<String, ProjectWorkflow> draftProjectWorkflowMap = new HashMap<>();

        for (ProjectWorkflow draftProjectWorkflow : projectWorkflowService.getProjectWorkflows(
            projectId, draftProjectVersion)) {

            draftProjectWorkflowMap.put(draftProjectWorkflow.getUuidAsString(), draftProjectWorkflow);
        }

        for (ProjectWorkflow publishedProjectWorkflow : projectWorkflowService.getProjectWorkflows(
            projectId, projectVersion)) {

            Workflow duplicatedWorkflow = workflowService.duplicateWorkflow(publishedProjectWorkflow.getWorkflowId());

            ProjectWorkflow draftProjectWorkflow = draftProjectWorkflowMap.remove(
                publishedProjectWorkflow.getUuidAsString());

            if (draftProjectWorkflow == null) {
                projectWorkflowService.addWorkflow(
                    projectId, draftProjectVersion, duplicatedWorkflow.getId(), publishedProjectWorkflow.getUuid(),
                    publishedProjectWorkflow.getType());

                continue;
            }

            String draftWorkflowId = draftProjectWorkflow.getWorkflowId();

            draftProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.update(draftProjectWorkflow);

            workflowTestConfigurationService.updateWorkflowId(draftWorkflowId, duplicatedWorkflow.getId());
            workflowNodeTestOutputService.updateWorkflowId(draftWorkflowId, duplicatedWorkflow.getId());

            deleteDraftWorkflow(draftWorkflowId);
        }

        for (ProjectWorkflow draftProjectWorkflow : draftProjectWorkflowMap.values()) {
            projectWorkflowService.delete(List.of(Objects.requireNonNull(draftProjectWorkflow.getId())));

            deleteDraftWorkflow(draftProjectWorkflow.getWorkflowId());
        }

        projectService.restoreProjectVersionDates(projectId, projectVersion);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'AutomationProject', 'INTEGRATION_SETTINGS')")
    @Audited(event = AutomationProjectAuditEvents.AUTOMATION_PROJECT_UPDATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "name", value = "#name"),
        @AuditData(key = "category", value = "#category"),
        @AuditData(key = "permissionExpression", value = "#permissionExpression")
    })
    public void updateProject(
        long projectId, String name, String description, String category, List<String> tags,
        String permissionExpression) {
        Project project = getProjectOfAutomationProject(projectId);

        String currentName = project.getName();

        project.setName(name);
        project.setDescription(description);
        project.setCategoryId(resolveCategory(category));
        project.setTagIds(resolveTags(tags));

        projectService.update(project);

        if (!Objects.equals(currentName, name)) {
            Optional<ProjectCodeWorkflow> projectCodeWorkflow = projectCodeWorkflowService.fetchProjectCodeWorkflow(
                projectId);

            if (projectCodeWorkflow.isPresent()) {
                projectCodeWorkflowFacade.renameCodeWorkflowSource(projectId);
            }
        }

        if (permissionExpression != null) {
            automationProjectService.updatePermissionExpression(
                projectId, normalizePermissionExpression(permissionExpression));
        }
    }

    @Override
    @PreAuthorize("hasResourceScopeInEnvironment(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void updateProjectWorkflow(String workflowUuid, String label, String description) {
        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        getProjectOfAutomationProject(projectWorkflow.getProjectId());

        for (WorkflowUpdateGuard workflowUpdateGuard : workflowUpdateGuards) {
            workflowUpdateGuard.checkUpdatable(workflowId);
        }

        Workflow workflow = workflowService.getWorkflow(workflowId);

        Map<String, Object> definitionMap = JsonUtils.read(workflow.getDefinition(), new TypeReference<>() {});

        String currentLabel = workflow.getLabel();

        definitionMap.put("label", label);
        definitionMap.put("description", description == null ? "" : description);

        Workflow updatedWorkflow = workflowService.update(
            workflowId, JsonUtils.writeWithDefaultPrettyPrinter(definitionMap), workflow.getVersion());

        if (!Objects.equals(currentLabel, updatedWorkflow.getLabel())) {
            projectService.updateLastModified(
                projectWorkflow.getProjectId(), updatedWorkflow.getLastModifiedBy(),
                updatedWorkflow.getLastModifiedDate());
        }
    }

    @Override
    @PreAuthorize("hasPermission(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'INTEGRATION_SETTINGS')")
    @Audited(event = WorkflowAuditEvents.AUTOMATION_MULTIPLE_COPIES_ALLOWED_UPDATED, data = {
        @AuditData(key = "workflowUuid", value = "#workflowUuid"),
        @AuditData(key = "multipleCopiesAllowed", value = "#multipleCopiesAllowed")
    })
    public void updateProjectWorkflowMultipleCopiesAllowed(String workflowUuid, boolean multipleCopiesAllowed) {
        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        long projectId = projectWorkflow.getProjectId();

        getProjectOfAutomationProject(projectId);

        if (multipleCopiesAllowed && projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId)
            .isPresent()) {

            throw new CodeWorkflowNotCopyableException(workflowUuid);
        }

        automationProjectService.updateWorkflowMultipleCopiesAllowed(
            projectId, projectWorkflow.getUuid(), multipleCopiesAllowed);
    }

    @Override
    @PreAuthorize("hasPermission(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'INTEGRATION_SETTINGS')")
    @Audited(event = WorkflowAuditEvents.AUTOMATION_REFERENCES_ALLOWED_UPDATED, data = {
        @AuditData(key = "workflowUuid", value = "#workflowUuid"),
        @AuditData(key = "referencesAllowed", value = "#referencesAllowed")
    })
    public void updateProjectWorkflowReferencesAllowed(String workflowUuid, boolean referencesAllowed) {
        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        long projectId = projectWorkflow.getProjectId();

        Project project = getProjectOfAutomationProject(projectId);

        if (!referencesAllowed) {
            if (projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId)
                .isPresent()) {

                throw new CodeWorkflowNotCopyableException(workflowUuid);
            }

            if (isToolOnlyInDraftOrPublished(project, workflowId, workflowUuid)) {
                throw new ConfigurationException(
                    "Workflow template %s is called only by AI agents and cannot be limited to copies".formatted(
                        workflowUuid),
                    Map.of("workflowUuid", workflowUuid),
                    ConnectedUserProjectWorkflowErrorType.WORKFLOW_TEMPLATE_COPY_ONLY_NOT_ALLOWED);
            }
        }

        automationProjectService.updateWorkflowReferencesAllowed(
            projectId, projectWorkflow.getUuid(), referencesAllowed);
    }

    @Override
    @PreAuthorize("hasPermission(#workflowUuid, 'AutomationProjectWorkflow', "
        + "'INTEGRATION_SETTINGS')")
    @Audited(event = WorkflowAuditEvents.AUTOMATION_PERMISSION_EXPRESSION_UPDATED, data = {
        @AuditData(key = "workflowUuid", value = "#workflowUuid"),
        @AuditData(key = "permissionExpression", value = "#permissionExpression")
    })
    public void updateProjectWorkflowPermissionExpression(String workflowUuid, String permissionExpression) {
        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        getProjectOfAutomationProject(projectWorkflow.getProjectId());

        automationProjectService.updateWorkflowPermissionExpression(
            projectWorkflow.getProjectId(), projectWorkflow.getUuid(),
            normalizePermissionExpression(permissionExpression));
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public List<AutomationProjectCategoryDTO> getCategories() {
        Set<Long> categoryIds = getProjects().stream()
            .map(AutomationProjectDTO::categoryId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        return categoryService.getCategories()
            .stream()
            .filter(category -> categoryIds.contains(category.getId()))
            .map(category -> new AutomationProjectCategoryDTO(
                Objects.requireNonNull(category.getId(), "category id"), category.getName()))
            .toList();
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public List<AutomationProjectTagDTO> getTags() {
        Set<Long> tagIds = getProjects().stream()
            .flatMap(project -> project.tagIds()
                .stream())
            .collect(Collectors.toSet());

        return tagService.getTags()
            .stream()
            .filter(tag -> tagIds.contains(tag.getId()))
            .map(tag -> new AutomationProjectTagDTO(
                Objects.requireNonNull(tag.getId(), "tag id"), tag.getName()))
            .toList();
    }

    private Map<String, Long> getIntegrationIdsByComponentName(Environment environment, ConnectedUser connectedUser) {
        List<Long> integrationIds = integrationInstanceConfigurationService
            .getIntegrationInstanceConfigurations(environment, true)
            .stream()
            .map(IntegrationInstanceConfiguration::getIntegrationId)
            .distinct()
            .toList();

        if (integrationIds.isEmpty()) {
            return Map.of();
        }

        Map<String, Long> integrationIdsByComponentName = new HashMap<>();

        for (Integration integration : integrationService.getIntegrations(integrationIds)) {
            if (!embeddedPermissionEvaluator.evaluate(integration.getPermissionExpression(), connectedUser)) {
                continue;
            }

            integrationIdsByComponentName.merge(integration.getComponentName(), integration.getId(), Math::min);
        }

        return integrationIdsByComponentName;
    }

    private AutomationProjectDTO filterWorkflowTemplates(
        AutomationProjectDTO project, ConnectedUser connectedUser,
        Map<String, Long> integrationIdsByComponentName, AutomationProjectConfiguration configuration) {

        List<ConnectedUserWorkflowTemplateDTO> visibleTemplates = project.workflowTemplates()
            .stream()
            .filter(template -> embeddedPermissionEvaluator.evaluate(
                template.permissionExpression(), connectedUser))
            .map(template -> template.withIntegrationIds(integrationIdsByComponentName))
            .map(template -> markProvided(template, configuration))
            .toList();

        return new AutomationProjectDTO(
            project.id(), project.name(), project.description(), project.categoryId(), project.tagIds(),
            project.published(), project.version(), project.lastPublishedVersion(), visibleTemplates,
            project.permissionExpression(), project.codeWorkflowProject(), project.automationHubVisible(),
            project.configurationCount(), project.lastPublishedDate(), project.unpublishedChanges());
    }

    private ConnectedUserWorkflowTemplateDTO markProvided(
        ConnectedUserWorkflowTemplateDTO template, AutomationProjectConfiguration configuration) {

        Set<String> providedComponentNames = connectedUserReferenceDeploymentManager.getProvidedComponentNames(
            configuration, template.workflowUuid());

        return template.withProvided(providedComponentNames);
    }

    private void deleteDraftWorkflow(String workflowId) {
        for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
            workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
        }

        workflowTestConfigurationService.delete(workflowId);

        workflowService.delete(workflowId);
    }

    private static List<ConnectedUserWorkflowTemplateDTO.Input> toInputs(Workflow workflow) {
        List<Workflow.Input> inputs = workflow.getInputs();
        Set<String> internalOnlyInputNames = InternalOnlyInputUtils.getInternalOnlyInputNames(workflow);

        return inputs.stream()
            .filter(input -> !internalOnlyInputNames.contains(input.name()))
            .map(input -> new ConnectedUserWorkflowTemplateDTO.Input(
                input.name(), input.label(), input.type(), input.required(),
                new WorkflowInput(input).getComponentInputReference()))
            .toList();
    }

    private static String normalizePermissionExpression(String permissionExpression) {
        return StringUtils.isBlank(permissionExpression) ? null : permissionExpression.trim();
    }

    private List<Project> getAutomationProjectProjects(Set<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return List.of();
        }

        return projectService.getProjects(List.copyOf(projectIds))
            .stream()
            .filter(project -> Objects.equals(project.getWorkspaceId(), Workspace.DEFAULT_WORKSPACE_ID))
            .sorted(Comparator.comparing(Project::getName, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    private Map<Long, AutomationProject> getAutomationProjects() {
        return automationProjectService.getAutomationProjects()
            .stream()
            .collect(Collectors.toMap(AutomationProject::getProjectId, Function.identity()));
    }

    private Project getProjectOfAutomationProject(long projectId) {
        Project project = projectService.getProject(projectId);

        Optional<AutomationProject> automationProject =
            automationProjectService.fetchAutomationProject(projectId);

        if (automationProject.isEmpty()) {
            throw new IllegalArgumentException(
                "Project with id " + projectId + " is not an automation project");
        }

        return project;
    }

    private Long resolveCategory(String categoryName) {
        if (StringUtils.isBlank(categoryName)) {
            return null;
        }

        Category category = categoryService.save(new Category(categoryName));

        return category.getId();
    }

    private List<Long> resolveTags(List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return List.of();
        }

        List<Tag> tags = tagService.save(
            tagNames.stream()
                .map(Tag::new)
                .toList());

        return tags.stream()
            .map(Tag::getId)
            .toList();
    }

    private Map<Long, Long> getConfigurationCounts(Set<Long> projectIds, @Nullable Long environmentId) {
        return automationProjectConfigurationService.getConfigurations(projectIds)
            .stream()
            .filter(configuration -> environmentId == null || configuration.getEnvironmentId() == environmentId)
            .collect(
                Collectors.groupingBy(AutomationProjectConfiguration::getProjectId, Collectors.counting()));
    }

    private void copyWorkflowTemplateSettings(
        long sourceProjectId, UUID sourceWorkflowUuid, long targetProjectId, UUID targetWorkflowUuid) {

        String permissionExpression = automationProjectService.getWorkflowPermissionExpressions(sourceProjectId)
            .get(sourceWorkflowUuid);

        if (permissionExpression != null) {
            automationProjectService.updateWorkflowPermissionExpression(
                targetProjectId, targetWorkflowUuid, permissionExpression);
        }

        if (automationProjectService.isWorkflowMultipleCopiesAllowed(sourceProjectId, sourceWorkflowUuid)) {
            automationProjectService.updateWorkflowMultipleCopiesAllowed(targetProjectId, targetWorkflowUuid, true);
        }

        if (!automationProjectService.isWorkflowReferencesAllowed(sourceProjectId, sourceWorkflowUuid)) {
            automationProjectService.updateWorkflowReferencesAllowed(targetProjectId, targetWorkflowUuid, false);
        }
    }

    private boolean isToolOnlyInDraftOrPublished(Project project, String draftWorkflowId, String workflowUuid) {
        if (ToolOnlyWorkflowUtils.isToolOnly(workflowService.getWorkflow(draftWorkflowId))) {
            return true;
        }

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        if (lastPublishedProjectVersion == null) {
            return false;
        }

        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), lastPublishedProjectVersion.getVersion(), workflowUuid)
            .map(publishedProjectWorkflow -> ToolOnlyWorkflowUtils.isToolOnly(
                workflowService.getWorkflow(publishedProjectWorkflow.getWorkflowId())))
            .orElse(false);
    }

    private AutomationProjectDTO toDTO(
        Project project, AutomationProject automationProject, Set<Long> codeWorkflowProjectIds,
        int configurationCount) {

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(
            project.getId(), project.getLastProjectVersion());

        Map<UUID, String> workflowPermissionExpressions =
            automationProjectService.getWorkflowPermissionExpressions(project.getId());
        Set<UUID> workflowMultipleCopiesAllowed =
            automationProjectService.getWorkflowMultipleCopiesAllowed(project.getId());
        Set<UUID> workflowReferencesNotAllowed =
            automationProjectService.getWorkflowReferencesNotAllowed(project.getId());

        List<ConnectedUserWorkflowTemplateDTO> workflowTemplates = projectWorkflows.stream()
            .map(projectWorkflow -> {
                Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                return new ConnectedUserWorkflowTemplateDTO(
                    projectWorkflow.getUuidAsString(), workflow.getLabel(), workflow.getDescription(),
                    Objects.toString(workflow.getLastModifiedDate(), null),
                    workflowComponentResolver.getTriggerComponents(workflow),
                    workflowComponentResolver.getTaskComponents(workflow), toInputs(workflow),
                    workflowPermissionExpressions.get(projectWorkflow.getUuid()), projectWorkflow.getWorkflowId(),
                    workflowMultipleCopiesAllowed.contains(projectWorkflow.getUuid()),
                    !workflowReferencesNotAllowed.contains(projectWorkflow.getUuid()));
            })
            .filter(Objects::nonNull)
            .toList();

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        boolean published = lastPublishedProjectVersion != null;
        Integer lastPublishedVersion = published ? lastPublishedProjectVersion.getVersion() : null;

        boolean unpublishedChanges = !published || projectVersionWorkflowChangeFacade.hasUnpublishedChanges(project);

        return new AutomationProjectDTO(
            project.getId(), project.getName(), project.getDescription(), project.getCategoryId(),
            project.getTagIds(), published, project.getLastProjectVersion(), lastPublishedVersion, workflowTemplates,
            automationProject.getPermissionExpression(), codeWorkflowProjectIds.contains(project.getId()),
            true, configurationCount, project.getLastPublishedDate(), unpublishedChanges);
    }

    private AutomationProjectDTO toPublishedDTO(
        Project project, AutomationProject automationProject, Set<Long> codeWorkflowProjectIds) {

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        return toPublishedDTO(
            project, automationProject,
            lastPublishedProjectVersion == null ? null : lastPublishedProjectVersion.getVersion(), true,
            projectWorkflow -> true, codeWorkflowProjectIds);
    }

    private AutomationProjectDTO toPublishedDTO(
        Project project, AutomationProject automationProject, @Nullable Integer publishedVersion,
        boolean automationHubVisible, Predicate<ProjectWorkflow> projectWorkflowFilter,
        Set<Long> codeWorkflowProjectIds) {

        List<ConnectedUserWorkflowTemplateDTO> workflowTemplates;

        if (publishedVersion == null) {
            workflowTemplates = List.of();
        } else {
            List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(
                project.getId(), publishedVersion);

            Map<UUID, String> workflowPermissionExpressions =
                automationProjectService.getWorkflowPermissionExpressions(project.getId());
            Set<UUID> workflowMultipleCopiesAllowed =
                automationProjectService.getWorkflowMultipleCopiesAllowed(project.getId());
            Set<UUID> workflowReferencesNotAllowed =
                automationProjectService.getWorkflowReferencesNotAllowed(project.getId());

            workflowTemplates = projectWorkflows.stream()
                .filter(projectWorkflowFilter)
                .map(projectWorkflow -> {
                    Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                    return new ConnectedUserWorkflowTemplateDTO(
                        projectWorkflow.getUuidAsString(), workflow.getLabel(), workflow.getDescription(),
                        Objects.toString(workflow.getLastModifiedDate(), null),
                        workflowComponentResolver.getTriggerComponents(workflow),
                        workflowComponentResolver.getTaskComponents(workflow), toInputs(workflow),
                        workflowPermissionExpressions.get(projectWorkflow.getUuid()), null,
                        workflowMultipleCopiesAllowed.contains(projectWorkflow.getUuid()),
                        !workflowReferencesNotAllowed.contains(projectWorkflow.getUuid()));
                })
                .filter(Objects::nonNull)
                .toList();
        }

        return new AutomationProjectDTO(
            project.getId(), project.getName(), project.getDescription(), project.getCategoryId(),
            project.getTagIds(), publishedVersion != null, project.getLastProjectVersion(), publishedVersion,
            workflowTemplates, automationProject.getPermissionExpression(),
            codeWorkflowProjectIds.contains(project.getId()), automationHubVisible, 0, project.getLastPublishedDate());
    }
}
