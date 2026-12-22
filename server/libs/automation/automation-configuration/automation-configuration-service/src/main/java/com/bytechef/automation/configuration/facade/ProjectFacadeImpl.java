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

package com.bytechef.automation.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.audit.ProjectAuditEvents;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.SharedTemplate;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectPublishResultDTO;
import com.bytechef.automation.configuration.dto.ProjectTemplateDTO;
import com.bytechef.automation.configuration.dto.ProjectTemplateDTO.ComponentDefinitionTuple;
import com.bytechef.automation.configuration.dto.ProjectTemplateDTO.WorkflowInfo;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedProjectDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.listener.ProjectVersionDeleteEventListener;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowSource;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@Transactional
@Service
public class ProjectFacadeImpl implements ProjectFacade, ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(ProjectFacadeImpl.class);

    private static final String CODE_WORKFLOW_ENTRY_PREFIX = "code-workflow.";

    private ApplicationContext applicationContext;
    private final BoundedZipReader boundedZipReader;
    private final CategoryService categoryService;
    private final ComponentDefinitionHelper componentDefinitionHelper;
    private final boolean eeEdition;
    private final PreBuiltTemplateService preBuiltTemplateService;
    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;
    private final ProjectVisibilityFilter projectVisibilityFilter;
    private final ProjectWorkflowService projectWorkflowService;
    private final ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final String publicUrl;
    private final SharedTemplateFileStorage sharedTemplateFileStorage;
    private final SharedTemplateService sharedTemplateService;
    private final TagService tagService;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final WorkflowNodeTestOutputService workflowNodeTestOutputService;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final List<ProjectDeleteEventListener> projectDeleteEventListeners;
    private final List<ProjectContentContributor> projectContentContributors;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI2"
    })
    public ProjectFacadeImpl(
        @Value("${bytechef.edition:CE}") String edition,
        ApplicationProperties applicationProperties, CategoryService categoryService,
        ComponentDefinitionHelper componentDefinitionHelper, PreBuiltTemplateService preBuiltTemplateService,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        ProjectWorkflowService projectWorkflowService,
        ProjectDeploymentService projectDeploymentService, ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade,
        ProjectVisibilityFilter projectVisibilityFilter,
        ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry,
        ProjectDeploymentFacade projectDeploymentFacade, ProjectWorkflowFacade projectWorkflowFacade,
        SharedTemplateFileStorage sharedTemplateFileStorage, SharedTemplateService sharedTemplateService,
        TagService tagService, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        WorkflowNodeTestOutputService workflowNodeTestOutputService,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners,
        List<ProjectDeleteEventListener> projectDeleteEventListeners,
        List<ProjectContentContributor> projectContentContributors) {

        validateEdition(edition);

        this.boundedZipReader = BoundedZipReader.of(applicationProperties);
        this.categoryService = categoryService;
        this.componentDefinitionHelper = componentDefinitionHelper;
        this.eeEdition = "EE".equalsIgnoreCase(edition);
        this.preBuiltTemplateService = preBuiltTemplateService;
        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
        this.projectWorkflowService = projectWorkflowService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectVersionWorkflowChangeFacade = projectVersionWorkflowChangeFacade;
        this.projectVisibilityFilter = projectVisibilityFilter;
        this.resourceVisibilityPolicyRegistry = resourceVisibilityPolicyRegistry;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.publicUrl = applicationProperties.getPublicUrl();
        this.sharedTemplateFileStorage = sharedTemplateFileStorage;
        this.sharedTemplateService = sharedTemplateService;
        this.tagService = tagService;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowNodeTestOutputService = workflowNodeTestOutputService;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.projectDeleteEventListeners = projectDeleteEventListeners;
        this.projectContentContributors = projectContentContributors;
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_CREATED, data = {
        @AuditData(key = "projectId", value = "#result"),
        @AuditData(key = "name", value = "#projectDTO.name"),
        @AuditData(key = "workspaceId", value = "#projectDTO.workspaceId")
    })
    @PreAuthorize("hasPermission(#projectDTO.workspaceId, 'Workspace', 'PROJECT_CREATE')")
    public long createProject(ProjectDTO projectDTO) {
        Project project = projectDTO.toProject();

        applyCreateVisibility(project, projectDTO.visibility());

        Category category = projectDTO.category();

        if (category != null) {
            category = categoryService.save(category);

            project.setCategory(category);
        }

        List<Tag> tags = checkTags(projectDTO.tags());

        if (!tags.isEmpty()) {
            project.setTags(tags);
        }

        project = projectService.create(project);

        return project.getId();
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_DELETED, data = {
        @AuditData(key = "projectId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'PROJECT_DELETE')")
    public void deleteProject(long id) {
        projectService.getProject(id);

        for (ProjectDeleteEventListener projectDeleteEventListener : projectDeleteEventListeners) {
            projectDeleteEventListener.onBeforeDeleteProject(id);
        }

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getAllProjectDeployments(id);

        for (ProjectDeployment projectDeployment : projectDeployments) {
            projectDeploymentFacade.deleteProjectDeployment(projectDeployment.getId());
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(id);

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

        projectService.delete(id);

// TODO find a way to delete ll tags not referenced anymore
//        project.getTagIds()
//            .forEach(tagService::delete);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_VERSION_DELETED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#projectVersion")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')")
    public void deleteProjectVersion(long id, int projectVersion) {
        projectService.getPublishedProjectVersion(id, projectVersion);

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getAllProjectDeployments(id);

        if (CollectionUtils.anyMatch(
            projectDeployments, projectDeployment -> projectDeployment.getProjectVersion() == projectVersion)) {

            throw new ConfigurationException(
                "Project version v=%s is used by a deployment".formatted(projectVersion),
                ProjectErrorType.PROJECT_VERSION_DEPLOYED);
        }

        Map<String, ProjectVersionDeleteEventListener> projectVersionDeleteEventListeners =
            applicationContext.getBeansOfType(ProjectVersionDeleteEventListener.class);

        for (ProjectVersionDeleteEventListener projectVersionDeleteEventListener : projectVersionDeleteEventListeners
            .values()) {

            projectVersionDeleteEventListener.onBeforeDeleteProjectVersion(id, projectVersion);
        }

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(id, projectVersion)) {
            deleteProjectWorkflow(projectWorkflow);
        }

        projectService.removeProjectVersion(id, projectVersion);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_SHARED_DELETED, data = {
        @AuditData(key = "projectId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'PROJECT_SETTINGS')")
    public void deleteSharedProject(long id) {
        Project project = projectService.getProject(id);

        SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(
            UUID.fromString(Objects.requireNonNull(project.getUuid())));

        sharedTemplateFileStorage.deleteFile(sharedTemplate.getTemplate());

        sharedTemplate.setTemplate(null);

        sharedTemplateService.update(sharedTemplate);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_DUPLICATED, data = {
        @AuditData(key = "sourceProjectId", value = "#id"),
        @AuditData(key = "projectId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    // Duplicating reads a source project and then creates a project and its workflows, so it needs the authority to do
    // both: WORKFLOW_VIEW alone let a view-only member bypass PROJECT_CREATE, and PROJECT_CREATE alone would drop the
    // read requirement. The two are independently composable in a custom role, so neither implies the other. The copy
    // lands in the source's workspace, which is the workspace the 'Project' token resolves to.
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_VIEW') and hasPermission(#id, 'Project', 'PROJECT_CREATE')")
    public ProjectDTO duplicateProject(long id) {
        Project project = projectService.getProject(id);

        Project newProject = new Project();

        newProject.setName(generateName(project.getName()));
        newProject.setTagIds(project.getTagIds());
        newProject.setWorkspaceId(project.getWorkspaceId());

        Optional<CodeWorkflowSource> codeWorkflowSource = fetchCodeWorkflowSource(id);

        if (codeWorkflowSource.isPresent()) {
            newProject = projectService.create(newProject);

            CodeWorkflowSource source = codeWorkflowSource.get();

            long newProjectId = Objects.requireNonNull(newProject.getId());

            deployCodeWorkflowSource(newProjectId, source.language(), source.source());

            duplicateProjectContent(id, newProjectId, getCodeProjectContentContributors());

            return toProjectDTO(projectService.getProject(newProjectId));
        }

        List<String> workflowIds = copyWorkflowIds(
            getOrdinaryProjectWorkflows(project.getId(), project.getLastProjectVersion())
                .stream()
                .map(ProjectWorkflow::getWorkflowId)
                .toList());

        newProject = projectService.create(newProject);

        long newProjectId = Objects.requireNonNull(newProject.getId());

        for (String workflowId : workflowIds) {
            projectWorkflowService.addWorkflow(newProjectId, newProject.getLastProjectVersion(), workflowId);
        }

        duplicateProjectContent(id, newProjectId, projectContentContributors);

        return toProjectDTO(newProject);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_EXPORTED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#projectVersion")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_VIEW')")
    public byte[] exportProject(long id, @Nullable Integer projectVersion) {
        return createTemplate(id, projectVersion, null, false);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_SHARED_EXPORTED, data = {
        @AuditData(key = "projectId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'PROJECT_SETTINGS')")
    public void exportSharedProject(long id, String description) {
        Project project = projectService.getProject(id);

        String fileName = "project_" + project.getUuid() + ".zip";

        byte[] projectData = createTemplate(id, null, description, true);

        FileEntry fileEntry =
            sharedTemplateFileStorage.storeFileContent(fileName, new ByteArrayInputStream(projectData));

        sharedTemplateService.save(UUID.fromString(Objects.requireNonNull(project.getUuid())), fileEntry);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public ProjectDTO getProject(long id) {
        Project project = projectService.getProject(id);

        ProjectDTO projectDTO = toProjectDTO(project);

        return projectDTO.withUnpublishedChanges(hasUnpublishedChanges(project));
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Project getProjectEntity(long id) {
        return projectService.getProject(id);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    @Transactional(readOnly = true)
    public List<Project> getNonSystemProjects() {
        return projectService.getProjects(null, null, null, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getOwnedProjectIds(Collection<Long> projectIds, Set<ProjectOwner> projectOwners) {
        return projectOwnershipService.getOwnedProjectIds(projectIds, projectOwners);
    }

    @Override
    @Transactional(readOnly = true)
    @Nullable
    public ProjectTemplateDTO getProjectTemplate(String id, boolean sharedProject) {
        byte[] data;

        if (sharedProject) {
            SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

            if (sharedTemplate.getTemplate() == null) {
                throw new IllegalStateException("Shared template is not available");
            }

            try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
                data = inputStream.readAllBytes();
            } catch (IOException e) {
                throw new RuntimeException("Failed to import shared project", e);
            }
        } else {
            try {
                data = preBuiltTemplateService.getPrebuiltTemplateData(id);
            } catch (HttpClientErrorException.NotFound notFound) {
                return null;
            }
        }

        TemplateFiles templateFiles = readTemplate(data, true);

        ProjectInfo projectInfo = JsonUtils.read(templateFiles.projectJson, ProjectInfo.class);
        Template template = JsonUtils.read(templateFiles.templateJson, Template.class);

        List<Workflow> workflows = getWorkflows(templateFiles);

        List<ComponentDefinitionTuple> componentDefinitions = getComponentDefinitions(workflows);

        ProjectTemplateDTO.ProjectInfo newProjectInfo = new ProjectTemplateDTO.ProjectInfo(
            projectInfo.name, projectInfo.description);
        List<WorkflowInfo> workflowInfos = workflows.stream()
            .map(workflow -> toWorkflowInfo(workflow, componentDefinitions))
            .toList();

        List<String> categories = template.categories == null || template.categories.isEmpty()
            ? List.of("other") : template.categories;

        return new ProjectTemplateDTO(
            template.authorName, template.authorEmail, template.authorRole, template.authorSocialLinks,
            categories, componentDefinitions, template.description, Boolean.TRUE.equals(template.featured), id,
            template.lastModifiedDate, newProjectInfo, template.projectVersion, publicUrl, workflowInfos);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectTemplateDTO> getPreBuiltProjectTemplates(String query, String category) {
        return preBuiltTemplateService.getFiles("projects")
            .stream()
            .map(fileItem -> {
                try {
                    ProjectTemplateDTO projectTemplateDTO = getProjectTemplate(
                        EncodingUtils.base64EncodeToString(fileItem.path()), false);

                    if (projectTemplateDTO == null) {
                        return null;
                    }

                    if (StringUtils.isEmpty(query) && StringUtils.isEmpty(category)) {
                        return projectTemplateDTO;
                    } else {
                        if (StringUtils.isNotEmpty(query)) {
                            ProjectTemplateDTO.ProjectInfo projectInfo = projectTemplateDTO.project();

                            if (StringUtils.containsIgnoreCase(projectTemplateDTO.description(), query) ||
                                StringUtils.containsIgnoreCase(projectInfo.name(), query) ||
                                StringUtils.containsIgnoreCase(projectInfo.description(), query)) {

                                return projectTemplateDTO;
                            }
                        }

                        if (StringUtils.isNotEmpty(category)) {
                            List<String> categories = projectTemplateDTO.categories();

                            if (categories != null && categories.contains(category)) {
                                return projectTemplateDTO;
                            }
                        }

                        return null;
                    }
                } catch (Exception e) {
                    log.error("Failed to get workflow template", e);

                    return null;
                }

            })
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    @Transactional(readOnly = true)
    public List<ProjectDTO> getProjects(Long categoryId, Boolean projectDeployments, Long tagId, Status status) {
        return getProjects(null, categoryId, tagId, projectDeployments, status, true, null);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectVersion> getProjectVersions(long id) {
        return projectService.getProjectVersions(id);
    }

    @Override
    @Transactional(readOnly = true)
    public SharedProjectDTO getSharedProject(String projectUuid) {
        SharedProjectDTO sharedProjectDTO = null;
        Optional<SharedTemplate> sharedTemplateOptional = sharedTemplateService.fetchSharedTemplate(
            UUID.fromString(projectUuid));

        if (sharedTemplateOptional.isPresent()) {
            SharedTemplate sharedTemplate = sharedTemplateOptional.get();

            if (sharedTemplate.getTemplate() == null) {
                sharedProjectDTO = new SharedProjectDTO(false);
            } else {
                try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
                    TemplateFiles templateFiles = readTemplate(inputStream.readAllBytes(), true);

                    Template template = JsonUtils.read(templateFiles.templateJson, Template.class);

                    sharedProjectDTO = new SharedProjectDTO(
                        template.description, true, template.projectVersion, publicUrl);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to import shared project", e);
                }
            }
        }

        return sharedProjectDTO;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectDTO> getWorkspaceProjects(
        Boolean apiCollections, Long categoryId, boolean includeAllFields, Boolean projectDeployments, Status status,
        Long tagId, long workspaceId) {

        return getProjects(
            apiCollections, categoryId, tagId, projectDeployments, status, includeAllFields, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    public List<ProjectWorkflowDTO> getWorkspaceProjectWorkflows(long workspaceId) {
        return projectWorkflowService.getProjectWorkflows(getVisibleWorkspaceProjectIds(workspaceId))
            .stream()
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .map(projectWorkflow -> new ProjectWorkflowDTO(
                workflowService.getWorkflow(projectWorkflow.getWorkflowId()), projectWorkflow, false))
            .toList();
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_IMPORTED, data = {
        @AuditData(key = "projectId", value = "#result"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')")
    public long importProject(byte[] projectData, long workspaceId) {
        return importProjectTemplate(projectData, workspaceId);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_TEMPLATE_IMPORTED, data = {
        @AuditData(key = "templateId", value = "#id"),
        @AuditData(key = "projectId", value = "#result"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')")
    public long importProjectTemplate(String id, long workspaceId, boolean sharedProject) {
        byte[] data;

        if (sharedProject) {
            SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

            try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
                data = inputStream.readAllBytes();
            } catch (IOException e) {
                throw new RuntimeException("Failed to import shared project", e);
            }
        } else {
            data = preBuiltTemplateService.getPrebuiltTemplateData(id);
        }

        return importProjectTemplate(data, workspaceId);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_PUBLISHED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#result"),
        @AuditData(key = "syncWithGit", value = "#syncWithGit")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')")
    public int publishProject(long id, String description, boolean syncWithGit) {
        return publishProject(id, description, syncWithGit, ProjectPublishOptions.DEFAULT);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_PUBLISHED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#result"),
        @AuditData(key = "syncWithGit", value = "#syncWithGit")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')")
    public int publishProject(long id, String description, boolean syncWithGit, ProjectPublishOptions options) {
        ProjectPublishResultDTO projectPublishResultDTO = publish(id, description, syncWithGit, options);

        return projectPublishResultDTO.draftProjectVersion();
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_PUBLISHED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#result.draftProjectVersion"),
        @AuditData(key = "syncWithGit", value = "#syncWithGit")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')")
    public ProjectPublishResultDTO publishProjectWithDraftWorkflows(
        long id, @Nullable String description, boolean syncWithGit) {

        return publish(id, description, syncWithGit, ProjectPublishOptions.DEFAULT);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_PUBLISHED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#result.draftProjectVersion"),
        @AuditData(key = "syncWithGit", value = "#syncWithGit")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')")
    public ProjectPublishResultDTO publishProjectWithDraftWorkflows(
        long id, @Nullable String description, boolean syncWithGit, ProjectPublishOptions options) {

        return publish(id, description, syncWithGit, options);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_VERSION_RESTORED, data = {
        @AuditData(key = "projectId", value = "#id"),
        @AuditData(key = "projectVersion", value = "#projectVersion")
    })
    @PreAuthorize("hasPermission(#id, 'Project', 'WORKFLOW_EDIT')")
    public void restoreProjectVersion(long id, int projectVersion) {
        Project project = projectService.getProject(id);

        projectService.getPublishedProjectVersion(id, projectVersion);

        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier != null) {
            Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(id);

            if (codeWorkflowInfo.isPresent()) {
                projectCodeWorkflowInfoSupplier.restoreCodeWorkflowSource(id, projectVersion);

                restoreProjectContent(id, projectVersion, getCodeProjectContentContributors());

                return;
            }
        }

        int draftProjectVersion = project.getLastProjectVersion();

        Map<String, ProjectWorkflow> draftProjectWorkflowMap = new HashMap<>();

        for (ProjectWorkflow draftProjectWorkflow : getOrdinaryProjectWorkflows(id, draftProjectVersion)) {
            draftProjectWorkflowMap.put(draftProjectWorkflow.getUuidAsString(), draftProjectWorkflow);
        }

        for (ProjectWorkflow publishedProjectWorkflow : getOrdinaryProjectWorkflows(id, projectVersion)) {
            Workflow duplicatedWorkflow = workflowService.duplicateWorkflow(publishedProjectWorkflow.getWorkflowId());

            ProjectWorkflow draftProjectWorkflow = draftProjectWorkflowMap.remove(
                publishedProjectWorkflow.getUuidAsString());

            if (draftProjectWorkflow == null) {
                projectWorkflowService.addWorkflow(
                    id, draftProjectVersion, duplicatedWorkflow.getId(), publishedProjectWorkflow.getUuid(),
                    publishedProjectWorkflow.getType());

                continue;
            }

            String draftWorkflowId = draftProjectWorkflow.getWorkflowId();

            draftProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.update(draftProjectWorkflow);

            workflowTestConfigurationService.updateWorkflowId(draftWorkflowId, duplicatedWorkflow.getId());
            workflowNodeTestOutputService.updateWorkflowId(draftWorkflowId, duplicatedWorkflow.getId());

            deleteWorkflow(draftWorkflowId);
        }

        for (ProjectWorkflow draftProjectWorkflow : draftProjectWorkflowMap.values()) {
            deleteProjectWorkflow(draftProjectWorkflow);
        }

        restoreProjectContent(id, projectVersion, projectContentContributors);

        projectService.restoreProjectVersionDates(id, projectVersion);
    }

    @Override
    @Audited(event = ProjectAuditEvents.PROJECT_UPDATED, data = {
        @AuditData(key = "projectId", value = "#projectDTO.id"),
        @AuditData(key = "name", value = "#projectDTO.name")
    })
    @PreAuthorize("hasPermission(#projectDTO.id, 'Project', 'WORKFLOW_EDIT')")
    public void updateProject(ProjectDTO projectDTO) {
        List<Tag> tags = checkTags(projectDTO.tags());

        Project project = projectDTO.toProject();
        Category category = projectDTO.category();

        if (category != null) {
            category = categoryService.save(category);

            project.setCategory(category);
        }

        project.setTags(tags);

        Project currentProject = projectService.getProject(Objects.requireNonNull(project.getId()));

        String currentName = currentProject.getName();

        projectService.update(project);

        if (!Objects.equals(currentName, project.getName())) {
            renameCodeWorkflowSource(currentProject.getId());
        }
    }

    @Override
    @SuppressFBWarnings("EI")
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    private void applyCreateVisibility(Project project, @Nullable ResourceVisibility requestedVisibility) {
        if (!eeEdition) {
            if (requestedVisibility != null && requestedVisibility != ResourceVisibility.WORKSPACE
                && log.isInfoEnabled()) {

                log.info(
                    "Forcing WORKSPACE visibility for project (requested={}, eeEdition=false)", requestedVisibility);
            }

            project.setVisibility(ResourceVisibility.WORKSPACE);

            return;
        }

        ResourceVisibility visibility = requestedVisibility == null
            ? resourceVisibilityPolicyRegistry.defaultVisibility(ProjectVisibilityFilter.PROJECT)
            : requestedVisibility;

        if (!resourceVisibilityPolicyRegistry.supports(ProjectVisibilityFilter.PROJECT, visibility)) {
            throw new ConfigurationException(
                "Project does not support %s visibility".formatted(visibility),
                ProjectErrorType.UNSUPPORTED_VISIBILITY);
        }

        project.setVisibility(visibility);
    }

    private static void validateEdition(String edition) {
        if (edition == null || !("CE".equalsIgnoreCase(edition) || "EE".equalsIgnoreCase(edition))) {
            throw new IllegalStateException(
                "bytechef.edition must be CE or EE (case-insensitive); got '" + edition + "'");
        }
    }

    private List<Tag> checkTags(List<Tag> tags) {
        return CollectionUtils.isEmpty(tags) ? Collections.emptyList() : tagService.save(tags);
    }

    private static void duplicateProjectContent(
        long sourceProjectId, long duplicateProjectId, List<ProjectContentContributor> projectContentContributors) {

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            projectContentContributor.onProjectDuplicated(sourceProjectId, duplicateProjectId);
        }
    }

    private List<String> copyWorkflowIds(List<String> workflowIds) {
        List<String> newWorkflowIds = new ArrayList<>();

        for (String workflowId : workflowIds) {
            Workflow workflow = workflowService.getWorkflow(workflowId);

            workflow = workflowService.create(
                workflow.getDefinition(), workflow.getFormat(), workflow.getSourceType());

            newWorkflowIds.add(workflow.getId());
        }
        return newWorkflowIds;
    }

    private byte[] createTemplate(
        long id, @Nullable Integer projectVersion, @Nullable String description, boolean sharedTemplate) {

        Project project = projectService.getProject(id);

        int exportedProjectVersion = projectVersion == null ? project.getLastProjectVersion() : projectVersion;

        project.fetchProjectVersion(exportedProjectVersion)
            .orElseThrow(() -> new ConfigurationException(
                "Project version v=%s not found".formatted(exportedProjectVersion),
                ProjectErrorType.PROJECT_VERSION_NOT_FOUND));

        List<ProjectWorkflow> projectWorkflows = getOrdinaryProjectWorkflows(id, exportedProjectVersion);

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            if (sharedTemplate) {
                ZipEntry zipEntry = new ZipEntry("template.json");

                zipOutputStream.putNextEntry(zipEntry);

                String templateJson = JsonUtils.write(new Template(description, project.getLastProjectVersion()));

                zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

                zipOutputStream.closeEntry();
            }

            ZipEntry projectZipEntry = new ZipEntry("project.json");

            zipOutputStream.putNextEntry(projectZipEntry);

            String projectJson = JsonUtils.write(new ProjectInfo(project));

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            Optional<CodeWorkflowSource> codeWorkflowSource = fetchCodeWorkflowSource(id);

            if (codeWorkflowSource.isPresent()) {
                CodeWorkflowSource source = codeWorkflowSource.get();

                ZipEntry codeWorkflowZipEntry = new ZipEntry(CODE_WORKFLOW_ENTRY_PREFIX + source.language());

                zipOutputStream.putNextEntry(codeWorkflowZipEntry);

                zipOutputStream.write(source.source()
                    .getBytes(StandardCharsets.UTF_8));

                zipOutputStream.closeEntry();
            }

            for (ProjectWorkflow projectWorkflow : projectWorkflows) {
                Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                ZipEntry workflowZipEntry = new ZipEntry(String.format("workflow-%s.json", projectWorkflow.getUuid()));

                zipOutputStream.putNextEntry(workflowZipEntry);

                String workflowJson = JsonUtils.write(workflow.getDefinition());

                zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));

                zipOutputStream.closeEntry();
            }

            for (ProjectContentContributor projectContentContributor : projectContentContributors) {
                Map<String, byte[]> projectContent = projectContentContributor.exportProjectContent(
                    id, exportedProjectVersion);

                for (Map.Entry<String, byte[]> entry : projectContent.entrySet()) {
                    zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));

                    zipOutputStream.write(entry.getValue());

                    zipOutputStream.closeEntry();
                }
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to export project", e);
        }
    }

    private void deleteProjectWorkflow(ProjectWorkflow projectWorkflow) {
        projectWorkflowService.delete(List.of(Objects.requireNonNull(projectWorkflow.getId())));

        deleteWorkflow(projectWorkflow.getWorkflowId());
    }

    private void deleteWorkflow(String workflowId) {
        for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
            workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
        }

        workflowTestConfigurationService.delete(workflowId);

        workflowService.delete(workflowId);
    }

    private List<ProjectWorkflow> getOrdinaryProjectWorkflows(long projectId, int projectVersion) {
        return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .toList();
    }

    private String generateName(String oldName) {
        List<Project> projects = projectService.getProjects(null, null, null, null, null, null);
        int addendum = 0;

        for (Project curProject : projects) {
            String name = curProject.getName();

            if (name.startsWith(oldName)) {
                addendum++;
            }
        }

        return oldName + " (%s)".formatted(addendum);
    }

    private Category getCategory(Project project) {
        return project.getCategoryId() == null ? null : categoryService.getCategory(project.getCategoryId());
    }

    private List<Long> getVisibleWorkspaceProjectIds(long workspaceId) {
        return projectVisibilityFilter
            .filterVisible(projectService.getProjects(null, null, null, null, null, workspaceId))
            .stream()
            .map(Project::getId)
            .toList();
    }

    private List<ProjectDTO> getProjects(
        Boolean apiCollections, Long categoryId, Long tagId, Boolean projectDeployments, Status status,
        boolean includeAllFields, Long workspaceId) {

        List<Project> projects = projectVisibilityFilter.filterVisible(
            projectService.getProjects(apiCollections, categoryId, projectDeployments, tagId, status, workspaceId));

        if (includeAllFields) {
            List<Long> projectIds = projects.stream()
                .map(Project::getId)
                .toList();

            List<ProjectWorkflow> allProjectWorkflows = projectWorkflowService.getProjectWorkflows(projectIds)
                .stream()
                .filter(projectWorkflow -> !projectWorkflow.getType()
                    .isGenerated())
                .toList();

            List<Category> categories = categoryService.getCategories(
                projects.stream()
                    .map(Project::getCategoryId)
                    .filter(Objects::nonNull)
                    .toList());

            List<Tag> allTags = tagService.getTags(
                projects.stream()
                    .flatMap(curProject -> CollectionUtils.stream(curProject.getTagIds()))
                    .filter(Objects::nonNull)
                    .toList());

            Map<Long, Long> developmentDeploymentCounts = workspaceId == null
                ? null
                : projectDeploymentService
                    .getProjectDeployments(false, Environment.DEVELOPMENT, null, null, workspaceId)
                    .stream()
                    .collect(Collectors.groupingBy(ProjectDeployment::getProjectId, Collectors.counting()));

            ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
                projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

            Set<Long> codeWorkflowProjectIds = projectCodeWorkflowInfoSupplier == null
                ? Set.of()
                : Set.copyOf(projectCodeWorkflowInfoSupplier.getCodeWorkflowProjectIds());

            Map<Long, String> codeWorkflowLanguages = projectCodeWorkflowInfoSupplier == null
                ? Map.of()
                : projectCodeWorkflowInfoSupplier.getCodeWorkflowLanguages();

            Set<Long> projectIdsWithPublishableContent = getProjectIdsWithPublishableContent(projectIds);

            return CollectionUtils.map(
                projects,
                project -> {
                    ProjectDTO projectDTO = new ProjectDTO(
                        CollectionUtils.findFirstFilterOrElse(
                            categories,
                            category -> Objects.equals(project.getCategoryId(), category.getId()),
                            null),
                        project,
                        allProjectWorkflows.stream()
                            .filter(
                                projectWorkflow -> Objects.equals(projectWorkflow.getProjectId(), project.getId()) &&
                                    projectWorkflow.getProjectVersion() == project.getLastProjectVersion())
                            .map(ProjectWorkflow::getId)
                            .toList(),
                        CollectionUtils.filter(
                            allTags,
                            tag -> CollectionUtils.contains(project.getTagIds(), tag.getId())),
                        developmentDeploymentCounts == null
                            ? null
                            : Math.toIntExact(developmentDeploymentCounts.getOrDefault(project.getId(), 0L)),
                        codeWorkflowProjectIds.contains(project.getId()),
                        codeWorkflowLanguages.get(project.getId()));

                    if (projectIdsWithPublishableContent.contains(project.getId())) {
                        projectDTO = projectDTO.withPublishable(true);
                    }

                    return projectDTO.withUnpublishedChanges(hasUnpublishedChanges(project));
                });
        } else {
            return CollectionUtils.map(projects, ProjectDTO::new);
        }
    }

    private Set<Long> getProjectIdsWithPublishableContent(List<Long> projectIds) {
        Set<Long> projectIdsWithPublishableContent = new HashSet<>();

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            projectIdsWithPublishableContent.addAll(
                projectContentContributor.getProjectIdsWithPublishableContent(projectIds));
        }

        return projectIdsWithPublishableContent;
    }

    private boolean hasUnpublishedChanges(Project project) {
        if (project.getLastPublishedDate() == null) {
            return true;
        }

        return projectVersionWorkflowChangeFacade.hasUnpublishedChanges(project);
    }

    private List<Workflow> getWorkflows(TemplateFiles templateFiles) {
        List<Workflow> workflows = new ArrayList<>();
        List<String> workflowJsons = templateFiles.workflowJsons;

        for (int index = 0; index < workflowJsons.size(); index++) {
            String workflowJson = workflowJsons.get(index);

            workflows.add(
                new Workflow(
                    getTemplateWorkflowId(index, workflowJson), JsonUtils.read(workflowJson, String.class),
                    Workflow.Format.JSON));
        }

        return workflows;
    }

    /**
     * A template workflow's id stays the same for the same template, so a client can keep a workflow selected across
     * fetches: the first 8 bytes of a SHA-256 of its position and definition (the position keeps two identical
     * workflows apart).
     */
    private static String getTemplateWorkflowId(int index, String workflowJson) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest((index + ":" + workflowJson).getBytes(StandardCharsets.UTF_8));

            return HexFormat.of()
                .formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }

    private static WorkflowInfo toWorkflowInfo(
        Workflow workflow, List<ComponentDefinitionTuple> componentDefinitionTuples) {

        List<ComponentDefinition> workflowComponentDefinitions = componentDefinitionTuples.stream()
            .filter(componentDefinitionTuple -> Objects.equals(componentDefinitionTuple.key(), workflow.getId()))
            .findFirst()
            .map(ComponentDefinitionTuple::value)
            .orElse(List.of());

        return new WorkflowInfo(
            workflow.getId(), workflow.getLabel(), workflow.getDescription(),
            ComponentDefinitionHelper.toWorkflowDTO(workflow, workflowComponentDefinitions));
    }

    private List<ComponentDefinitionTuple> getComponentDefinitions(List<Workflow> workflows) {
        List<ComponentDefinitionTuple> componentDefinitions = new ArrayList<>();

        for (Workflow workflow : workflows) {
            String id = Objects.requireNonNull(workflow.getId());

            componentDefinitions.add(
                new ComponentDefinitionTuple(id, componentDefinitionHelper.getComponentDefinitions(workflow)));
        }

        return componentDefinitions;
    }

    private long importProjectTemplate(byte[] projectData, long workspaceId) {
        TemplateFiles templateFiles = readTemplate(projectData, false);

        ProjectInfo projectInfo = readProjectFileEntry(templateFiles.projectJson, ProjectInfo.class, "project.json");

        if (projectInfo == null || StringUtils.isBlank(projectInfo.name())) {
            throw new ConfigurationException(
                "The project file is not valid. The project.json entry has no project name.",
                ProjectErrorType.INVALID_PROJECT_FILE);
        }

        Project project = new Project();

        project.setName(projectInfo.name());
        project.setDescription(projectInfo.description());
        project.setWorkspaceId(workspaceId);

        ProjectDTO projectDTO = new ProjectDTO(project);

        long projectId = createProject(projectDTO);

        if (templateFiles.codeWorkflowLanguage != null) {
            deployCodeWorkflowSource(projectId, templateFiles.codeWorkflowLanguage, templateFiles.codeWorkflowSource);

            importProjectContent(
                projectId, workspaceId, templateFiles.contentFiles, getCodeProjectContentContributors());

            return projectId;
        }

        for (String workflowJson : templateFiles.workflowJsons) {
            String definition = readProjectFileEntry(workflowJson, String.class, "workflow");

            projectWorkflowFacade.addWorkflow(projectId, definition);
        }

        importProjectContent(projectId, workspaceId, templateFiles.contentFiles, projectContentContributors);

        return projectId;
    }

    private static void importProjectContent(
        long projectId, long workspaceId, Map<String, byte[]> templateContentFiles,
        List<ProjectContentContributor> projectContentContributors) {

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            Map<String, byte[]> contentFiles = getContentFiles(
                templateContentFiles, projectContentContributor.getContentDirectory());

            if (!contentFiles.isEmpty()) {
                projectContentContributor.importProjectContent(projectId, workspaceId, contentFiles);
            }
        }
    }

    private static void restoreProjectContent(
        long projectId, int projectVersion, List<ProjectContentContributor> projectContentContributors) {

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            projectContentContributor.restoreProjectContent(projectId, projectVersion);
        }
    }

    private ProjectPublishResultDTO publish(
        long id, @Nullable String description, boolean syncWithGit, ProjectPublishOptions options) {

        int newProjectVersion = projectService.publishProject(id, description, syncWithGit, options);

        int oldProjectVersion = newProjectVersion - 1;

        List<ProjectWorkflow> oldProjectWorkflows = projectWorkflowService.getProjectWorkflows(id, oldProjectVersion);

        List<ProjectPublishResultDTO.DraftWorkflow> draftWorkflows = new ArrayList<>();

        for (ProjectWorkflow oldProjectWorkflow : oldProjectWorkflows) {
            String oldWorkflowId = oldProjectWorkflow.getWorkflowId();

            Workflow duplicatedWorkflow = workflowService.duplicateWorkflowPreservingAudit(oldWorkflowId);

            oldProjectWorkflow.setProjectVersion(newProjectVersion);
            oldProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.publishWorkflow(id, oldProjectVersion, oldWorkflowId, oldProjectWorkflow);

            workflowTestConfigurationService.updateWorkflowId(oldWorkflowId, duplicatedWorkflow.getId());
            workflowNodeTestOutputService.updateWorkflowId(oldWorkflowId, duplicatedWorkflow.getId());

            ProjectWorkflowType projectWorkflowType = oldProjectWorkflow.getType();

            if (!projectWorkflowType.isGenerated()) {
                draftWorkflows.add(
                    new ProjectPublishResultDTO.DraftWorkflow(
                        oldProjectWorkflow.getUuidAsString(), duplicatedWorkflow.getId(),
                        duplicatedWorkflow.getVersion()));
            }
        }

        return new ProjectPublishResultDTO(newProjectVersion, draftWorkflows);
    }

    private TemplateFiles readTemplate(byte[] data, boolean sharedTemplate) {
        try {
            String projectJson = null;
            String templateJson = null;
            String codeWorkflowLanguage = null;
            String codeWorkflowSource = null;
            List<String> workflowJsons = new ArrayList<>();
            Map<String, byte[]> contentFiles = new LinkedHashMap<>();

            for (BoundedZipReader.Entry entry : boundedZipReader.read(data)) {
                String name = entry.name();

                if ("project.json".equals(name)) {
                    projectJson = new String(entry.data(), StandardCharsets.UTF_8);
                } else if ("template.json".equals(name)) {
                    templateJson = new String(entry.data(), StandardCharsets.UTF_8);
                } else if (name.startsWith(CODE_WORKFLOW_ENTRY_PREFIX)) {
                    codeWorkflowLanguage = name.substring(CODE_WORKFLOW_ENTRY_PREFIX.length());
                    codeWorkflowSource = new String(entry.data(), StandardCharsets.UTF_8);
                } else if (name.startsWith("workflow-") && name.endsWith(".json")) {
                    workflowJsons.add(new String(entry.data(), StandardCharsets.UTF_8));
                } else if (isContentFile(name)) {
                    contentFiles.put(name, entry.data());
                }
            }

            if (projectJson == null) {
                throw new ConfigurationException(
                    "The project file is not valid. Use a .zip file that you exported from a project.",
                    ProjectErrorType.INVALID_PROJECT_FILE);
            }

            if (sharedTemplate && templateJson == null) {
                throw new ConfigurationException(
                    "The project template is not valid. The template.json entry is missing.",
                    ProjectErrorType.INVALID_PROJECT_FILE);
            }

            return new TemplateFiles(
                templateJson, projectJson, workflowJsons, codeWorkflowLanguage, codeWorkflowSource, contentFiles);
        } catch (IOException e) {
            throw new ConfigurationException(
                "The project file is not a valid .zip file.", ProjectErrorType.INVALID_PROJECT_FILE);
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException(e.getMessage(), e, ProjectErrorType.INVALID_PROJECT_FILE);
        }
    }

    private static <T> T readProjectFileEntry(String json, Class<T> valueType, String entryName) {
        try {
            return JsonUtils.read(json, valueType);
        } catch (RuntimeException e) {
            throw new ConfigurationException(
                "The project file is not valid. The %s entry is not valid JSON.".formatted(entryName),
                ProjectErrorType.INVALID_PROJECT_FILE);
        }
    }

    private List<ProjectContentContributor> getCodeProjectContentContributors() {
        return projectContentContributors.stream()
            .filter(ProjectContentContributor::isCodeProjectSupported)
            .toList();
    }

    private Optional<CodeWorkflowSource> fetchCodeWorkflowSource(long projectId) {
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        return projectCodeWorkflowInfoSupplier == null
            ? Optional.empty()
            : projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId);
    }

    private void deployCodeWorkflowSource(long projectId, String language, String source) {
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier == null) {
            throw new IllegalStateException("Code workflows are not available in this edition");
        }

        projectCodeWorkflowInfoSupplier.deployCodeWorkflowSource(projectId, language, source);
    }

    private void renameCodeWorkflowSource(long projectId) {
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier == null) {
            return;
        }

        Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(projectId);

        if (codeWorkflowInfo.isPresent()) {
            projectCodeWorkflowInfoSupplier.renameCodeWorkflowSource(projectId);
        }
    }

    private boolean isContentFile(String name) {
        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            if (name.startsWith(projectContentContributor.getContentDirectory())) {
                return true;
            }
        }

        return false;
    }

    private static Map<String, byte[]> getContentFiles(Map<String, byte[]> contentFiles, String contentDirectory) {
        Map<String, byte[]> directoryContentFiles = new LinkedHashMap<>();

        for (Map.Entry<String, byte[]> entry : contentFiles.entrySet()) {
            String path = entry.getKey();

            if (path.startsWith(contentDirectory)) {
                directoryContentFiles.put(path, entry.getValue());
            }
        }

        return directoryContentFiles;
    }

    private ProjectDTO toProjectDTO(Project project) {
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier == null
            ? Optional.empty()
            : projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(project.getId());

        List<ProjectWorkflow> projectWorkflows = getOrdinaryProjectWorkflows(
            Objects.requireNonNull(project.getId()), project.getLastProjectVersion());

        ProjectDTO projectDTO = new ProjectDTO(
            getCategory(project), project,
            projectWorkflows.stream()
                .map(ProjectWorkflow::getId)
                .toList(),
            tagService.getTags(project.getTagIds()), codeWorkflowInfo.isPresent(),
            codeWorkflowInfo.map(CodeWorkflowInfo::language)
                .orElse(null));

        Set<Long> projectIdsWithPublishableContent = getProjectIdsWithPublishableContent(List.of(project.getId()));

        return projectIdsWithPublishableContent.isEmpty() ? projectDTO : projectDTO.withPublishable(true);
    }

    record ProjectInfo(String name, String description) {

        ProjectInfo(Project project) {
            this(project.getName(), project.getDescription());
        }
    }

    /**
     * The template.json entry of a template zip. {@code featured} marks a template the gallery highlights; templates
     * written before it existed leave it out, which reads as not featured.
     */
    private record Template(
        String authorName, String authorRole, String authorEmail, String authorSocialLinks, List<String> categories,
        String description, Boolean featured, Instant lastModifiedDate, Integer projectVersion) {

        public Template(String description, int lastProjectVersion) {
            this(
                null, null, null, null, Collections.emptyList(), description, false, Instant.now(), lastProjectVersion);
        }
    }

    @SuppressFBWarnings("EI")
    private record TemplateFiles(
        String templateJson, String projectJson, List<String> workflowJsons, String codeWorkflowLanguage,
        String codeWorkflowSource, Map<String, byte[]> contentFiles) {
    }
}
