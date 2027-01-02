/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.audit.ProjectAuditEvents;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ProjectCodeWorkflowFacadeImpl implements ProjectCodeWorkflowFacade {

    private static final Set<ProjectOwner> EMBEDDED_PROJECT_OWNERS =
        Set.of(ProjectOwner.EMBEDDED_AUTOMATION_PROJECT);

    private final CacheManager cacheManager;
    private final PermissionService permissionService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final ProjectFacade projectFacade;
    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final CodeWorkflowContainerService codeWorkflowContainerService;
    private final CodeWorkflowFileStorage codeWorkflowFileStorage;
    private final TagService tagService;
    private final ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final WorkflowConfigurationChecker workflowConfigurationChecker;
    private final boolean javaEnabled;

    @SuppressFBWarnings("EI")
    public ProjectCodeWorkflowFacadeImpl(
        ApplicationProperties applicationProperties, CacheManager cacheManager, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, ProjectFacade projectFacade,
        ProjectCodeWorkflowService projectCodeWorkflowService,
        CodeWorkflowContainerService codeWorkflowContainerService,
        CodeWorkflowFileStorage codeWorkflowFileStorage,
        ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade, TagService tagService,
        ProjectDeploymentFacade projectDeploymentFacade, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ComponentConnectionFacade componentConnectionFacade, WorkflowService workflowService,
        ProjectOwnershipService projectOwnershipService, PermissionService permissionService) {

        this.cacheManager = cacheManager;
        this.permissionService = permissionService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.projectFacade = projectFacade;
        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.codeWorkflowContainerService = codeWorkflowContainerService;
        this.codeWorkflowFileStorage = codeWorkflowFileStorage;
        this.projectCodeWorkflowDraftFacade = projectCodeWorkflowDraftFacade;
        this.tagService = tagService;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.workflowConfigurationChecker = new WorkflowConfigurationChecker(
            componentConnectionFacade, workflowService);

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow codeWorkflow = workflow.getCodeWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow.Java java = codeWorkflow.getJava();

        this.javaEnabled = java.isEnabled();
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_CREATED, data = {
        @AuditData(key = "projectId", value = "#result.id"),
        @AuditData(key = "name", value = "#name"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Project createEmptyCodeWorkflow(long workspaceId, String name, Language language) {
        return createEmptyCodeWorkflow(workspaceId, name, language, null, null, null);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_CREATED, data = {
        @AuditData(key = "projectId", value = "#result.id"),
        @AuditData(key = "name", value = "#name"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Project createEmptyCodeWorkflow(
        long workspaceId, String name, Language language, @Nullable String description, @Nullable Long categoryId,
        @Nullable List<String> tags) {
        validateName(name);

        if (language != Language.JAVASCRIPT && language != Language.PYTHON) {
            throw new ConfigurationException(
                "Create-empty supports JavaScript and Python only",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (projectService.fetchProject(name, workspaceId)
            .isPresent()) {

            throw new ConfigurationException(
                "A project named '" + name + "' already exists",
                CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }

        String template = readTemplate(language).replace("__NAME__", name);

        byte[] bytes = template.getBytes(StandardCharsets.UTF_8);

        ProjectDefinition projectDefinition;

        try {
            projectDefinition = loadProjectDefinition(language, bytes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        Project project = createProject(workspaceId, projectDefinition, description, categoryId, tags);

        projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);

        return project;
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<Language> fetchCodeWorkflowLanguage(long projectId) {
        Optional<ProjectCodeWorkflow> projectCodeWorkflowOptional =
            projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId);

        if (projectCodeWorkflowOptional.isEmpty()) {
            return Optional.empty();
        }

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflowOptional.get();

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        return Optional.of(codeWorkflowContainer.getLanguage());
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<Project> getCodeWorkflowProjects() {
        List<Long> projectIds = projectCodeWorkflowService.getCodeWorkflowProjectIds();

        if (projectIds.isEmpty()) {
            return List.of();
        }

        Set<Long> embeddedProjectIds = projectOwnershipService.getOwnedProjectIds(
            projectIds, EMBEDDED_PROJECT_OWNERS);

        return projectService.getProjects(projectIds)
            .stream()
            .filter(project -> !embeddedProjectIds.contains(project.getId()))
            .toList();
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CodeWorkflowSourceDTO getCodeWorkflowSource(long projectId) {
        SourceVersion sourceVersion = readSourceVersion(projectId);

        CodeWorkflowContainer codeWorkflowContainer = sourceVersion.latestCodeWorkflowContainer();

        if (codeWorkflowContainer == null) {
            throw new IllegalArgumentException("No code workflow found for project id=" + projectId);
        }

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "Java code workflows have no editable source", CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        String source = codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());

        return new CodeWorkflowSourceDTO(projectId, language, source, sourceVersion.version());
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE') and "
        + "hasPermission(#workspaceId, 'Workspace', 'PROJECT_PUBLISH')")
    public void save(long workspaceId, byte[] bytes, Language language) {
        save(workspaceId, bytes, language, ProjectPublishOptions.DEFAULT);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE') and "
        + "hasPermission(#workspaceId, 'Workspace', 'PROJECT_PUBLISH')")
    public void save(long workspaceId, byte[] bytes, Language language, ProjectPublishOptions options) {
        publish(workspaceId, bytes, language, options);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE') and "
        + "hasPermission(#workspaceId, 'Workspace', 'PROJECT_PUBLISH') and "
        + "(!#enable or (hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_CREATE', #environment) and "
        + "hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_EDIT', #environment)))")
    public void save(long workspaceId, byte[] bytes, Language language, Environment environment, boolean enable) {
        save(workspaceId, bytes, language, environment, enable, ProjectPublishOptions.DEFAULT);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE') and "
        + "hasPermission(#workspaceId, 'Workspace', 'PROJECT_PUBLISH') and "
        + "(!#enable or hasPermission(#workspaceId, 'Workspace', 'DEPLOYMENT_CREATE'))")
    public void save(
        long workspaceId, byte[] bytes, Language language, Environment environment, boolean enable,
        ProjectPublishOptions options) {

        PublishedProject publishedProject = publish(workspaceId, bytes, language, options);

        if (enable) {
            enableProjectVersion(publishedProject.project(), publishedProject.projectVersion(), environment);
        }
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public int updateCodeWorkflowSource(long projectId, String content, @Nullable Integer version) {
        CodeWorkflowContainer codeWorkflowContainer = getCodeWorkflowContainer(projectId);

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "Java code workflows have no editable source", CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        Project project = projectService.getProject(projectId);

        if (isEmbeddedBridgeProject(project)) {
            throw new ConfigurationException(
                "Embedded-bridge catalog projects cannot be edited in the code editor; redeploy them through the " +
                    "embedded deploy endpoint instead",
                CodeWorkflowErrorType.EMBEDDED_BRIDGE_PROJECT_NOT_EDITABLE);
        }

        CodeWorkflowContainer checkedCodeWorkflowContainer = null;

        if (version != null) {
            SourceVersion sourceVersion = readSourceVersion(projectId);

            if (sourceVersion.version() != version) {
                throw createSourceVersionConflictException(projectId, version, sourceVersion.version());
            }

            checkedCodeWorkflowContainer = Objects.requireNonNull(sourceVersion.latestCodeWorkflowContainer());
        }

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        ProjectDefinition projectDefinition;

        try {
            projectDefinition = loadProjectDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        if (!Objects.equals(projectDefinition.getName(), project.getName())) {
            project = renameProject(project, projectDefinition.getName());
        }

        try {
            if (checkedCodeWorkflowContainer == null) {
                projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);
            } else {
                projectCodeWorkflowDraftFacade.saveDraft(
                    project, projectDefinition, bytes, language, checkedCodeWorkflowContainer);
            }
        } catch (RuntimeException exception) {
            if (version != null && hasCause(exception, OptimisticLockingFailureException.class)) {
                if (hasCause(exception, DuplicateKeyException.class)) {
                    throw createSourceVersionConflictException(projectId, version);
                }

                throw createSourceVersionConflictException(projectId, version, getSourceVersion(projectId));
            }

            throw exception;
        }

        return getSourceVersion(projectId);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void deployCodeWorkflowSource(long projectId, Language language, String content) {
        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "Java code workflows have no editable source", CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        Project project = projectService.getProject(projectId);

        saveDraftWithProjectName(project, language, content);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void renameCodeWorkflowSource(long projectId) {
        Project project = projectService.getProject(projectId);

        CodeWorkflowContainer codeWorkflowContainer = getCodeWorkflowContainer(projectId);

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "A Java code workflow takes its name from its JAR; change the name in the project definition and " +
                    "upload the JAR again",
                CodeWorkflowErrorType.CODE_WORKFLOW_NAME_MISMATCH);
        }

        String content = codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());

        saveDraftWithProjectName(project, language, content);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void restoreCodeWorkflowSource(long projectId, int projectVersion) {
        Project project = projectService.getProject(projectId);

        Optional<ProjectCodeWorkflow> projectCodeWorkflowOptional =
            projectCodeWorkflowService.fetchPublishedProjectCodeWorkflow(projectId, projectVersion + 1);

        if (projectCodeWorkflowOptional.isEmpty()) {
            throw new ConfigurationException(
                "Project version " + projectVersion + " has no code workflow source to restore",
                CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflowOptional.get();

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            if (!javaEnabled) {
                throw new ConfigurationException(
                    "Java code workflows are disabled", CodeWorkflowErrorType.JAVA_CODE_WORKFLOW_DISABLED);
            }

            byte[] bytes = readCodeWorkflowFileBytes(codeWorkflowContainer);

            projectCodeWorkflowDraftFacade.saveDraft(
                project, readProjectDefinition(language, bytes), bytes, language);

            return;
        }

        String content = codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());

        saveDraftWithProjectName(project, language, content);
    }

    private void saveDraftWithProjectName(Project project, Language language, String content) {
        String projectName = project.getName();

        validateName(projectName);

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        ProjectDefinition projectDefinition = readProjectDefinition(language, bytes);

        if (!Objects.equals(projectDefinition.getName(), projectName)) {
            String renamedContent = rewriteDeclaredName(content, projectDefinition.getName(), projectName);

            bytes = renamedContent.getBytes(StandardCharsets.UTF_8);

            projectDefinition = readProjectDefinition(language, bytes);

            if (!Objects.equals(projectDefinition.getName(), projectName)) {
                throw new ConfigurationException(
                    "Could not rename the code workflow to '" + projectName +
                        "'; declare the project name as a plain string literal",
                    CodeWorkflowErrorType.CODE_WORKFLOW_NAME_MISMATCH);
            }
        }

        projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);
    }

    private byte[] readCodeWorkflowFileBytes(CodeWorkflowContainer codeWorkflowContainer) {
        return codeWorkflowFileStorage.readCodeWorkflowFileBytes(codeWorkflowContainer.getWorkflows());
    }

    private PublishedProject publish(
        long workspaceId, byte[] bytes, Language language, ProjectPublishOptions options) {

        if (language == Language.RUBY) {
            throw new ConfigurationException(
                "Uploading of Ruby code workflows is temporarily disabled",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (!javaEnabled && language == Language.JAVA) {
            throw new ConfigurationException(
                "Uploading of Java code workflows is disabled",
                CodeWorkflowErrorType.JAVA_CODE_WORKFLOW_UPLOAD_DISABLED);
        }

        ProjectDefinition projectDefinition;

        try {
            projectDefinition = loadProjectDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        Optional<Project> sameNamedProjectOptional = projectService.fetchProject(
            projectDefinition.getName(), workspaceId);

        Project project;

        if (sameNamedProjectOptional.isPresent()) {
            Project sameNamedProject = sameNamedProjectOptional.get();

            validateDeployTarget(sameNamedProject);

            project = updateProject(sameNamedProject, projectDefinition);
        } else {
            project = createProject(workspaceId, projectDefinition);
        }

        int projectVersion = deployInto(project, projectDefinition, bytes, language, options);

        return new PublishedProject(project, projectVersion);
    }

    private void validateDeployTarget(Project project) {
        long projectId = Objects.requireNonNull(project.getId());

        if (!permissionService.hasResourceScope(projectId, "Project", "WORKFLOW_EDIT") ||
            !permissionService.hasResourceScope(projectId, "Project", "PROJECT_PUBLISH")) {

            throw new AccessDeniedException(
                "Not allowed to edit and publish the project named '" + project.getName() + "'");
        }

        Optional<ProjectCodeWorkflow> projectCodeWorkflowOptional =
            projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId);

        if (projectCodeWorkflowOptional.isEmpty()) {
            throw new ConfigurationException(
                "A project named '" + project.getName() + "' already exists and is not a code workflow project",
                CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }
    }

    private Project renameProject(Project project, String name) {
        validateName(name);

        Long projectId = project.getId();

        boolean nameTaken = projectService.fetchProject(name, project.getWorkspaceId())
            .filter(existingProject -> !Objects.equals(existingProject.getId(), projectId))
            .isPresent();

        if (nameTaken) {
            throw new ConfigurationException(
                "A project named '" + name + "' already exists", CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }

        project.setName(name);

        return projectService.update(project);
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.indexOf('"') >= 0 || name.indexOf('\\') >= 0
            || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {

            throw new ConfigurationException(
                "Invalid code workflow name: must not be blank or contain quotes, backslashes, or newlines",
                CodeWorkflowErrorType.INVALID_CODE_WORKFLOW_NAME);
        }
    }

    private ProjectDefinition readProjectDefinition(Language language, byte[] bytes) {
        try {
            return loadProjectDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }
    }

    private static String rewriteDeclaredName(String content, String declaredName, String newName) {
        for (String quote : List.of("\"", "'")) {
            String literal = quote + declaredName + quote;

            int index = content.indexOf(literal);

            if (index >= 0) {
                return content.substring(0, index) + quote + newName + quote +
                    content.substring(index + literal.length());
            }
        }

        return content;
    }

    private int deployInto(
        Project project, ProjectDefinition projectDefinition, byte[] bytes, Language language,
        ProjectPublishOptions options) {

        int projectVersion = project.getLastProjectVersion();

        projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);

        projectFacade.publishProject(Objects.requireNonNull(project.getId()), null, false, options);

        return projectVersion;
    }

    private void enableProjectVersion(Project project, int projectVersion, Environment environment) {
        long projectId = Objects.requireNonNull(project.getId());

        Optional<ProjectDeployment> projectDeployment = projectDeploymentService.fetchProjectDeployment(
            projectId, environment);

        if (projectDeployment.isPresent()) {
            moveProjectDeployment(projectDeployment.get(), projectVersion);
        } else {
            createEnabledProjectDeployment(project, projectVersion, environment);
        }
    }

    private void createEnabledProjectDeployment(Project project, int projectVersion, Environment environment) {
        long projectId = Objects.requireNonNull(project.getId());

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setName(project.getName());
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(projectVersion);

        List<String> workflowIds = projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = workflowIds.stream()
            .map(ProjectCodeWorkflowFacadeImpl::toProjectDeploymentWorkflow)
            .toList();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            projectDeployment, projectDeploymentWorkflows, List.of());

        for (String workflowId : workflowIds) {
            if (!workflowConfigurationChecker.requiresConfiguration(workflowId, Map.of(), List.of())) {
                projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);
            }
        }

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
    }

    private void moveProjectDeployment(ProjectDeployment projectDeployment, int projectVersion) {
        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId());
        long projectId = Objects.requireNonNull(projectDeployment.getProjectId());

        List<ProjectWorkflow> allProjectWorkflows = projectWorkflowService.getProjectWorkflows(projectId);

        Map<String, String> workflowIdUuids = allProjectWorkflows.stream()
            .collect(
                Collectors.toMap(
                    ProjectWorkflow::getWorkflowId, ProjectWorkflow::getUuidAsString,
                    (firstUuid, secondUuid) -> firstUuid));

        Map<String, ProjectDeploymentWorkflow> deployedWorkflowUuidProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId)
                .stream()
                .filter(projectDeploymentWorkflow -> workflowIdUuids.containsKey(
                    projectDeploymentWorkflow.getWorkflowId()))
                .collect(
                    Collectors.toMap(
                        projectDeploymentWorkflow -> workflowIdUuids.get(projectDeploymentWorkflow.getWorkflowId()),
                        Function.identity(), (firstWorkflow, secondWorkflow) -> firstWorkflow));

        List<ProjectWorkflow> versionProjectWorkflows = allProjectWorkflows.stream()
            .filter(projectWorkflow -> projectWorkflow.getProjectVersion() == projectVersion)
            .toList();

        List<String> newWorkflowIds = new ArrayList<>();
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : versionProjectWorkflows) {
            String workflowId = projectWorkflow.getWorkflowId();
            ProjectDeploymentWorkflow deployedProjectDeploymentWorkflow =
                deployedWorkflowUuidProjectDeploymentWorkflows.get(projectWorkflow.getUuidAsString());

            if (deployedProjectDeploymentWorkflow == null) {
                newWorkflowIds.add(workflowId);

                projectDeploymentWorkflows.add(toProjectDeploymentWorkflow(workflowId));

                continue;
            }

            projectDeploymentWorkflows.add(
                toCarriedProjectDeploymentWorkflow(workflowId, deployedProjectDeploymentWorkflow));
        }

        projectDeployment.setProjectVersion(projectVersion);

        projectDeploymentFacade.updateProjectDeployment(projectDeployment, projectDeploymentWorkflows, List.of());

        for (String newWorkflowId : newWorkflowIds) {
            if (!workflowConfigurationChecker.requiresConfiguration(newWorkflowId, Map.of(), List.of())) {
                projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, newWorkflowId, true);
            }
        }

        if (!projectDeployment.isEnabled()) {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
        }
    }

    private ProjectDeploymentWorkflow toCarriedProjectDeploymentWorkflow(
        String workflowId, ProjectDeploymentWorkflow deployedProjectDeploymentWorkflow) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        Map<String, ?> inputs = deployedProjectDeploymentWorkflow.getInputs();
        List<ProjectDeploymentWorkflowConnection> connections = deployedProjectDeploymentWorkflow.getConnections();

        projectDeploymentWorkflow.setConnections(connections);
        projectDeploymentWorkflow.setEnabled(
            deployedProjectDeploymentWorkflow.isEnabled() &&
                !workflowConfigurationChecker.requiresConfiguration(workflowId, inputs, connections));
        projectDeploymentWorkflow.setInputs(inputs);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    private static ProjectDeploymentWorkflow toProjectDeploymentWorkflow(String workflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(List.of());
        projectDeploymentWorkflow.setInputs(Map.of());
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    private int getSourceVersion(long projectId) {
        SourceVersion sourceVersion = readSourceVersion(projectId);

        return sourceVersion.version();
    }

    private SourceVersion readSourceVersion(long projectId) {
        int version = 0;
        long latestProjectCodeWorkflowId = Long.MIN_VALUE;
        CodeWorkflowContainer latestCodeWorkflowContainer = null;

        for (ProjectCodeWorkflow projectCodeWorkflow : projectCodeWorkflowService.getProjectCodeWorkflows(projectId)) {
            CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
                projectCodeWorkflow.getCodeWorkflowContainerId());

            version += codeWorkflowContainer.getVersion();

            Long projectCodeWorkflowId = projectCodeWorkflow.getId();

            long id = projectCodeWorkflowId == null ? Long.MIN_VALUE : projectCodeWorkflowId;

            if (latestCodeWorkflowContainer == null || id >= latestProjectCodeWorkflowId) {
                latestProjectCodeWorkflowId = id;
                latestCodeWorkflowContainer = codeWorkflowContainer;
            }
        }

        return new SourceVersion(version, latestCodeWorkflowContainer);
    }

    private static ConfigurationException createSourceVersionConflictException(
        long projectId, int version, int currentVersion) {

        return new ConfigurationException(
            ("Code workflow project %d was modified after version %d was read (current version %d), so nothing was " +
                "written. Call getCodeWorkflowSource to read the source again, re-apply your changes to it and retry " +
                "updateCodeWorkflowSource with the version it returns.").formatted(projectId, version, currentVersion),
            CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT);
    }

    private static ConfigurationException createSourceVersionConflictException(long projectId, int version) {
        return new ConfigurationException(
            ("Code workflow project %d was modified after version %d was read, so nothing was written. Call " +
                "getCodeWorkflowSource to read the source again, re-apply your changes to it and retry " +
                "updateCodeWorkflowSource with the version it returns.").formatted(projectId, version),
            CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT);
    }

    private static boolean hasCause(Throwable throwable, Class<? extends Throwable> causeClass) {
        Throwable cause = throwable;

        while (cause != null) {
            if (causeClass.isInstance(cause)) {
                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }

    private CodeWorkflowContainer getCodeWorkflowContainer(long projectId) {
        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflowService.getProjectCodeWorkflow(projectId);

        return codeWorkflowContainerService.getCodeWorkflowContainer(projectCodeWorkflow.getCodeWorkflowContainerId());
    }

    private boolean isEmbeddedBridgeProject(Project project) {
        Set<Long> embeddedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(project.getId()), EMBEDDED_PROJECT_OWNERS);

        return !embeddedProjectIds.isEmpty();
    }

    private Project createProject(long workspaceId, ProjectDefinition projectDefinition) {
        return createProject(workspaceId, projectDefinition, null, null, null);
    }

    private Project createProject(
        long workspaceId, ProjectDefinition projectDefinition, @Nullable String description,
        @Nullable Long categoryId, @Nullable List<String> tags) {

        Project project = new Project();

        project.setDescription(
            description == null || description.isBlank()
                ? projectDefinition.getDescription()
                    .orElse(null)
                : description);
        project.setName(projectDefinition.getName());
        project.setWorkspaceId(workspaceId);

        if (categoryId != null) {
            project.setCategory(new Category(categoryId));
        }

        if (tags != null && !tags.isEmpty()) {
            project.setTags(
                tagService.save(
                    tags.stream()
                        .map(Tag::new)
                        .toList()));
        }

        return projectService.create(project);
    }

    /**
     * Security Note: PATH_TRAVERSAL_IN - Temporary files are created with system-generated names in the temp directory,
     * not user-controlled paths. Access is restricted to administrators.
     */
    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private ProjectDefinition loadProjectDefinition(Language language, byte[] bytes) throws IOException {
        Path path = Files.createTempFile("code_workflow_project", language.getExtension());

        Files.write(path, bytes);

        URI uri = path.toUri();

        try {
            ProjectHandler projectHandler = ProjectHandlerLoader.loadProjectHandler(
                uri.toURL(), language, uri.toString() + UUID.randomUUID(), cacheManager);

            return projectHandler.getDefinition();
        } finally {
            Files.delete(path);
        }
    }

    private Project updateProject(Project project, ProjectDefinition projectDefinition) {
        project.setDescription(
            projectDefinition.getDescription()
                .orElse(null));

        return projectService.update(project);
    }

    private static String readTemplate(Language language) {
        String resource = "code-workflow-templates/starter." + language.getExtension();

        try (InputStream inputStream = ProjectCodeWorkflowFacadeImpl.class.getClassLoader()
            .getResourceAsStream(resource)) {

            if (inputStream == null) {
                throw new IllegalStateException("Missing starter template: " + resource);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private record PublishedProject(Project project, int projectVersion) {
    }

    private record SourceVersion(int version, @Nullable CodeWorkflowContainer latestCodeWorkflowContainer) {
    }
}
