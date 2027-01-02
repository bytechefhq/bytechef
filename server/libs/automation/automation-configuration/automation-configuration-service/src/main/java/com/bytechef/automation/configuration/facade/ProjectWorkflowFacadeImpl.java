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
import com.bytechef.automation.configuration.audit.ProjectWorkflowAuditEvents;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.SharedTemplate;
import com.bytechef.automation.configuration.domain.TemplateSource;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.dto.OrganizationTemplateContentDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedWorkflowDTO;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.dto.WorkflowTemplateDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.service.TemplateArchiveService;
import com.bytechef.automation.configuration.service.TemplateArchiveService.WorkflowTemplateFile;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.githubproxy.client.model.WorkflowTemplate;
import com.bytechef.platform.githubproxy.client.model.WorkflowTemplateAuthor;
import com.bytechef.platform.githubproxy.client.model.WorkflowTemplateSummary;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ProjectWorkflowFacadeImpl implements ProjectWorkflowFacade {

    private static final Logger log = LoggerFactory.getLogger(ProjectWorkflowFacadeImpl.class);

    private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

    private final BoundedZipReader boundedZipReader;
    private final ComponentDefinitionHelper componentDefinitionHelper;
    private final EnvironmentService environmentService;
    private final ObjectProvider<OrganizationTemplateReader> organizationTemplateReaderProvider;
    private final PreBuiltTemplateService preBuiltTemplateService;
    private final List<ProjectContentContributor> projectContentContributors;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;
    private final ProjectWorkflowService projectWorkflowService;
    private final String publicUrl;
    private final SharedTemplateFileStorage sharedTemplateFileStorage;
    private final SharedTemplateService sharedTemplateService;
    private final TemplateArchiveService templateArchiveService;
    private final WorkflowCacheManager workflowCacheManager;
    private final WorkflowFacade workflowFacade;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final ObjectProvider<WorkflowNodeTestOutputFacade> workflowNodeTestOutputFacadeProvider;
    private final ObjectProvider<WorkflowTestConfigurationFacade> workflowTestConfigurationFacadeProvider;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final List<WorkflowUpdateGuard> workflowUpdateGuards;
    private final WorkflowValidatorFacade workflowValidatorFacade;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowFacadeImpl(
        ComponentDefinitionHelper componentDefinitionHelper, PreBuiltTemplateService preBuiltTemplateService,
        ApplicationProperties applicationProperties, EnvironmentService environmentService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade,
        ProjectWorkflowService projectWorkflowService, SharedTemplateFileStorage sharedTemplateFileStorage,
        SharedTemplateService sharedTemplateService, WorkflowCacheManager workflowCacheManager,
        WorkflowFacade workflowFacade, List<WorkflowPreDeleteListener> workflowPreDeleteListeners,
        WorkflowService workflowService,
        ObjectProvider<WorkflowNodeTestOutputFacade> workflowNodeTestOutputFacadeProvider,
        ObjectProvider<WorkflowTestConfigurationFacade> workflowTestConfigurationFacadeProvider,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        WorkflowValidatorFacade workflowValidatorFacade, List<ProjectContentContributor> projectContentContributors,
        List<WorkflowUpdateGuard> workflowUpdateGuards,
        TemplateArchiveService templateArchiveService,
        ObjectProvider<OrganizationTemplateReader> organizationTemplateReaderProvider) {

        this.boundedZipReader = BoundedZipReader.of(applicationProperties);
        this.componentDefinitionHelper = componentDefinitionHelper;
        this.preBuiltTemplateService = preBuiltTemplateService;
        this.projectContentContributors = projectContentContributors;
        this.environmentService = environmentService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.projectVersionWorkflowChangeFacade = projectVersionWorkflowChangeFacade;
        this.projectWorkflowService = projectWorkflowService;
        this.publicUrl = applicationProperties.getPublicUrl();
        this.sharedTemplateFileStorage = sharedTemplateFileStorage;
        this.sharedTemplateService = sharedTemplateService;
        this.workflowCacheManager = workflowCacheManager;
        this.workflowFacade = workflowFacade;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.workflowService = workflowService;
        this.workflowNodeTestOutputFacadeProvider = workflowNodeTestOutputFacadeProvider;
        this.workflowTestConfigurationFacadeProvider = workflowTestConfigurationFacadeProvider;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowUpdateGuards = workflowUpdateGuards;
        this.workflowValidatorFacade = workflowValidatorFacade;
        this.templateArchiveService = templateArchiveService;
        this.organizationTemplateReaderProvider = organizationTemplateReaderProvider;
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_CREATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "workflowId", value = "#result?.workflowId")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE')")
    public ProjectWorkflow addWorkflow(long projectId, String definition) {
        String jsonDefinition = toJsonDefinition(definition);

        workflowValidatorFacade.validateNoDuplicateNodeNames(jsonDefinition);
        workflowValidatorFacade.validateHasEnabledTrigger(jsonDefinition);

        Project project = projectService.getProject(projectId);

        Workflow workflow = workflowService.create(jsonDefinition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            projectId, project.getLastProjectVersion(), workflow.getId());

        projectService.updateLastModified(projectId, workflow.getCreatedBy(), workflow.getCreatedDate());

        return projectWorkflow;
    }

    @Override
    public void deleteSharedWorkflow(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(projectWorkflow.getUuid());

        sharedTemplateFileStorage.deleteFile(sharedTemplate.getTemplate());

        sharedTemplate.setTemplate(null);

        sharedTemplateService.update(sharedTemplate);
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_DELETED, data = {
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasPermission(#workflowId, 'Workflow', 'WORKFLOW_DELETE')")
    public void deleteWorkflow(String workflowId) {
        checkAccessible(workflowId);

        Project project = projectService.getWorkflowProject(workflowId);

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(project.getId());

        for (ProjectDeployment projectDeployment : projectDeployments) {
            List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = projectDeploymentWorkflowService
                .getProjectDeploymentWorkflows(Validate.notNull(projectDeployment.getId(), "id"));

            if (CollectionUtils.anyMatch(
                projectDeploymentWorkflows,
                projectDeploymentWorkflow -> Objects.equals(projectDeploymentWorkflow.getWorkflowId(), workflowId))) {

                projectDeploymentWorkflows.stream()
                    .filter(
                        projectDeploymentWorkflow -> Objects.equals(
                            projectDeploymentWorkflow.getWorkflowId(), workflowId))
                    .findFirst()
                    .ifPresent(
                        projectDeploymentWorkflow -> projectDeploymentWorkflowService.delete(
                            projectDeploymentWorkflow.getId()));
            }
        }

        for (ProjectVersion projectVersion : project.getProjectVersions()) {
            projectWorkflowService.delete(project.getId(), projectVersion.getVersion(), workflowId);
        }

        for (WorkflowPreDeleteListener listener : workflowPreDeleteListeners) {
            listener.onWorkflowPreDelete(workflowId);
        }

        workflowTestConfigurationService.delete(workflowId);

        workflowService.delete(workflowId);

        projectService.updateLastModified(Validate.notNull(project.getId(), "id"));
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_DUPLICATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "sourceWorkflowId", value = "#workflowId"),
        @AuditData(key = "workflowId", value = "#result")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE')")
    public String duplicateWorkflow(long projectId, String workflowId) {
        checkAccessible(workflowId);

        Project project = projectService.getWorkflowProject(workflowId);

        Workflow sourceWorkflow = workflowService.getWorkflow(workflowId);

        Map<String, Object> definitionMap = JsonUtils.read(sourceWorkflow.getDefinition(), new TypeReference<>() {});

        definitionMap.put("label", MapUtils.getString(definitionMap, "label", "(2)") + " (2)");

        Workflow workflow = workflowService.create(
            JsonUtils.writeWithDefaultPrettyPrinter(definitionMap), sourceWorkflow.getFormat(),
            sourceWorkflow.getSourceType());

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), workflow.getId());

        projectService.updateLastModified(projectId, workflow.getCreatedBy(), workflow.getCreatedDate());

        workflowTestConfigurationService.copyWorkflowTestConfigurations(workflowId, workflow.getId());

        return workflow.getId();
    }

    @Override
    public void exportSharedWorkflow(String workflowId, String description) {
        checkAccessible(workflowId);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createWorkflowArchive(
            projectWorkflow.getProjectId(), projectWorkflow.getProjectVersion(), projectWorkflow.getUuidAsString(),
            description);

        String fileName = "workflow_" + projectWorkflow.getUuid() + ".zip";

        FileEntry fileEntry = sharedTemplateFileStorage.storeFileContent(
            fileName, new ByteArrayInputStream(templateArchiveDTO.data()));

        sharedTemplateService.save(projectWorkflow.getUuid(), fileEntry);
    }

    @Override
    public List<WorkflowTemplateDTO> getPreBuiltWorkflowTemplates(String query, String category) {
        return preBuiltTemplateService.getWorkflowTemplates()
            .stream()
            .map(workflowTemplateSummary -> {
                try {
                    return toWorkflowTemplateDTO(workflowTemplateSummary);
                } catch (Exception e) {
                    log.error("Failed to map workflow template '{}'", workflowTemplateSummary.slug(), e);

                    return null;
                }
            })
            .filter(Objects::nonNull)
            .filter(workflowTemplateDTO -> matchesQueryAndCategory(workflowTemplateDTO, query, category))
            .toList();
    }

    private void checkAccessible(String workflowId) {
        for (WorkflowUpdateGuard workflowUpdateGuard : workflowUpdateGuards) {
            workflowUpdateGuard.checkAccessible(workflowId);
        }
    }

    private void checkUpdatable(String workflowId) {
        for (WorkflowUpdateGuard workflowUpdateGuard : workflowUpdateGuards) {
            workflowUpdateGuard.checkUpdatable(workflowId);
        }
    }

    private static boolean matchesQueryAndCategory(
        WorkflowTemplateDTO workflowTemplateDTO, String query, String category) {

        if (StringUtils.isEmpty(query) && StringUtils.isEmpty(category)) {
            return true;
        }

        if (StringUtils.isNotEmpty(query)) {
            WorkflowDTO workflowDTO = workflowTemplateDTO.workflow();

            if (Strings.CI.contains(workflowTemplateDTO.description(), query) ||
                Strings.CI.contains(workflowDTO.getLabel(), query) ||
                Strings.CI.contains(workflowDTO.getDescription(), query)) {

                return true;
            }
        }

        if (StringUtils.isNotEmpty(category)) {
            List<String> categories = workflowTemplateDTO.categories();

            return categories != null && categories.contains(category);
        }

        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectWorkflowDTO getProjectWorkflow(long projectWorkflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getProjectWorkflow(projectWorkflowId);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(projectWorkflow.getWorkflowId());

        return new ProjectWorkflowDTO(workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectWorkflowDTO getProjectWorkflow(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(workflowId);

        return new ProjectWorkflowDTO(workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
    }

    @Override
    @PreAuthorize("hasPermission(#workflowId, 'Workflow', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public long getWorkflowProjectId(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        return projectWorkflow.getProjectId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectWorkflowDTO> getProjectWorkflows() {
        return projectWorkflowService.getProjectWorkflows()
            .stream()
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .map(projectWorkflow -> workflowFacade.fetchWorkflow(projectWorkflow.getWorkflowId())
                .map(workflowDTO -> new ProjectWorkflowDTO(
                    workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO)))
                .orElse(null))
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectWorkflowDTO> getProjectWorkflows(long projectId) {
        Project project = projectService.getProject(projectId);

        return projectWorkflowService
            .getProjectWorkflows(project.getId(), project.getLastProjectVersion())
            .stream()
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .map(projectWorkflow -> {
                WorkflowDTO workflowDTO = workflowFacade.getWorkflow(projectWorkflow.getWorkflowId());

                return new ProjectWorkflowDTO(
                    workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
            })
            .sorted(
                (projectWorkflow1, projectWorkflow2) -> {
                    String label1 = projectWorkflow1.getLabel();
                    String label2 = projectWorkflow2.getLabel();

                    return label1.compareToIgnoreCase(label2);
                })
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectWorkflowDTO> getProjectVersionWorkflows(
        long projectId, int projectVersion, boolean includeAllFields) {

        if (includeAllFields) {
            return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
                .stream()
                .map(projectWorkflow -> {
                    WorkflowDTO workflowDTO = workflowFacade.getWorkflow(projectWorkflow.getWorkflowId());

                    return new ProjectWorkflowDTO(
                        workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
                })
                .toList();
        } else {
            return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
                .stream()
                .map(projectWorkflow -> new ProjectWorkflowDTO(
                    workflowService.getWorkflow(projectWorkflow.getWorkflowId()), projectWorkflow, false))
                .toList();
        }
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public VersionWorkflowChange getProjectVersionWorkflowChange(
        long projectId, int projectVersion, String workflowUuid) {

        return projectVersionWorkflowChangeFacade.getVersionWorkflowChange(projectId, projectVersion, workflowUuid);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public VersionWorkflowChanges getProjectVersionWorkflowChanges(long projectId, int projectVersion) {
        return projectVersionWorkflowChangeFacade.getVersionWorkflowChanges(projectId, projectVersion);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectVersion> getProjectWorkflowVersions(long projectId, String workflowUuid) {
        Set<Integer> workflowProjectVersions = projectWorkflowService.getProjectWorkflows(projectId, workflowUuid)
            .stream()
            .map(ProjectWorkflow::getProjectVersion)
            .collect(Collectors.toSet());

        return projectService.getProjectVersions(projectId)
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .filter(projectVersion -> workflowProjectVersions.contains(projectVersion.getVersion()))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SharedWorkflowDTO getSharedWorkflow(String workflowUuid) {
        SharedWorkflowDTO sharedWorkflowDTO = null;

        Optional<SharedTemplate> sharedTemplateOptional = sharedTemplateService.fetchSharedTemplate(
            UUID.fromString(workflowUuid));

        if (sharedTemplateOptional.isPresent()) {
            SharedTemplate sharedTemplate = sharedTemplateOptional.get();

            if (sharedTemplate.getTemplate() == null) {
                sharedWorkflowDTO = new SharedWorkflowDTO(false);
            } else {
                try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
                    TemplateFiles templateFiles = readTemplate(inputStream.readAllBytes());

                    WorkflowTemplateFile template =
                        JsonUtils.read(templateFiles.templateJson, WorkflowTemplateFile.class);

                    sharedWorkflowDTO = new SharedWorkflowDTO(
                        template.description(), true, template.projectVersion(), publicUrl);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to import shared project", e);
                }
            }
        }

        return sharedWorkflowDTO;
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowTemplateDTO getWorkflowTemplate(String id, TemplateSource source) {
        return switch (source) {
            case ORGANIZATION -> getOrganizationWorkflowTemplate(id);
            case PREBUILT -> toWorkflowTemplateDTO(preBuiltTemplateService.getWorkflowTemplate(id));
            case SHARED -> getSharedWorkflowTemplate(id);
        };
    }

    @Override
    @PreAuthorize("hasPermission(#workflowId, 'Workflow', 'WORKFLOW_EDIT')")
    public SampleOutputSaveResult saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId) {

        WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade = workflowNodeTestOutputFacadeProvider.getObject();

        return workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
            workflowId, workflowNodeName, sampleOutput, environmentId);
    }

    @Override
    @PreAuthorize("hasPermission(#workflowId, 'Workflow', 'WORKFLOW_EDIT')")
    public void saveWorkflowTestConnection(
        String workflowId, String workflowNodeName, String connectionKey, long connectionId, long environmentId) {

        WorkflowTestConfigurationFacade workflowTestConfigurationFacade =
            workflowTestConfigurationFacadeProvider.getObject();

        workflowTestConfigurationFacade.saveWorkflowTestConfigurationConnection(
            workflowId, workflowNodeName, connectionKey, connectionId, environmentId);
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_TEMPLATE_IMPORTED, data = {
        @AuditData(key = "templateId", value = "#id"),
        @AuditData(key = "source", value = "#source"),
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectWorkflowId", value = "#result")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE')")
    public long importWorkflowTemplate(long projectId, String id, TemplateSource source) {
        String definition = switch (source) {
            case ORGANIZATION -> getLabeledDefinition(getOrganizationTemplateContent(id));
            case PREBUILT -> {
                WorkflowTemplate workflowTemplate = preBuiltTemplateService.getWorkflowTemplate(id);

                yield String.valueOf(workflowTemplate.workflowDefinition());
            }
            case SHARED -> {
                SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

                TemplateFiles templateFiles = readTemplate(readSharedTemplateData(sharedTemplate));

                yield templateFiles.workflowJson;
            }
        };

        ProjectWorkflow projectWorkflow = addWorkflow(projectId, definition);

        return projectWorkflow.getId();
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_VERSION_RESTORED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectVersion", value = "#projectVersion"),
        @AuditData(key = "workflowUuid", value = "#workflowUuid")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_EDIT')")
    public void restoreProjectVersionWorkflow(long projectId, int projectVersion, String workflowUuid) {
        projectService.getPublishedProjectVersion(projectId, projectVersion);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(projectId, projectVersion, workflowUuid)
            .orElseThrow(() -> new ConfigurationException(
                "Workflow uuid=%s not found in project version v=%s".formatted(workflowUuid, projectVersion),
                ProjectErrorType.PROJECT_VERSION_WORKFLOW_NOT_FOUND));

        if (publishedProjectWorkflow.getType() != ProjectWorkflowType.WORKFLOW) {
            for (ProjectContentContributor projectContentContributor : projectContentContributors) {
                projectContentContributor.restoreProjectWorkflowContent(projectId, projectVersion, workflowUuid);
            }

            return;
        }

        Project project = projectService.getProject(projectId);

        int draftProjectVersion = project.getLastProjectVersion();

        Optional<ProjectWorkflow> draftProjectWorkflowOptional = projectWorkflowService.fetchProjectWorkflow(
            projectId, draftProjectVersion, workflowUuid);

        if (draftProjectWorkflowOptional.isEmpty()) {
            Workflow duplicatedWorkflow = workflowService.duplicateWorkflow(publishedProjectWorkflow.getWorkflowId());

            projectWorkflowService.addWorkflow(
                projectId, draftProjectVersion, duplicatedWorkflow.getId(), publishedProjectWorkflow.getUuid(),
                publishedProjectWorkflow.getType());

            projectService.updateLastModified(
                projectId, duplicatedWorkflow.getCreatedBy(), duplicatedWorkflow.getCreatedDate());

            return;
        }

        ProjectWorkflow draftProjectWorkflow = draftProjectWorkflowOptional.get();

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedProjectWorkflow.getWorkflowId());
        Workflow draftWorkflow = workflowService.getWorkflow(draftProjectWorkflow.getWorkflowId());

        updateWorkflow(draftWorkflow.getId(), publishedWorkflow.getDefinition(), draftWorkflow.getVersion());
    }

    @Override
    public ProjectWorkflowDTO updateWorkflow(String workflowId, String definition, int version) {
        checkUpdatable(workflowId);

        Workflow currentWorkflow = workflowService.getWorkflow(workflowId);

        String currentLabel = currentWorkflow.getLabel();

        workflowFacade.update(workflowId, definition, version);

        Workflow updatedWorkflow = workflowService.getWorkflow(workflowId);

        if (!Objects.equals(currentLabel, updatedWorkflow.getLabel())) {
            Project project = projectService.getWorkflowProject(workflowId);

            projectService.updateLastModified(
                Validate.notNull(project.getId(), "id"), updatedWorkflow.getLastModifiedBy(),
                updatedWorkflow.getLastModifiedDate());
        }

        for (String cacheName : WorkflowNodeOutputFacade.WORKFLOW_CACHE_NAMES) {
            for (Environment environment : environmentService.getEnvironments()) {
                workflowCacheManager.clearCacheForWorkflow(workflowId, cacheName, environment.ordinal());
            }
        }

        return getProjectWorkflow(workflowId);
    }

    private OrganizationTemplateContentDTO getOrganizationTemplateContent(String id) {
        return OrganizationTemplateHelper.getOrganizationTemplateContent(
            organizationTemplateReaderProvider, id, TemplateType.WORKFLOW);
    }

    private WorkflowTemplateDTO getOrganizationWorkflowTemplate(String id) {
        OrganizationTemplateContentDTO organizationTemplateContentDTO = getOrganizationTemplateContent(id);

        WorkflowTemplateFile workflowTemplateFile = new WorkflowTemplateFile(
            null, null, null, null, organizationTemplateContentDTO.categories(),
            organizationTemplateContentDTO.description(), organizationTemplateContentDTO.snapshotDate(),
            organizationTemplateContentDTO.sourceProjectVersion());

        return toWorkflowTemplateDTO(id, getLabeledDefinition(organizationTemplateContentDTO), workflowTemplateFile);
    }

    private String getLabeledDefinition(OrganizationTemplateContentDTO organizationTemplateContentDTO) {
        TemplateFiles templateFiles = readTemplate(organizationTemplateContentDTO.data());

        Map<String, Object> definitionMap = JsonUtils.read(
            toJsonDefinition(templateFiles.workflowJson), new TypeReference<>() {});

        definitionMap.put("label", organizationTemplateContentDTO.name());

        return JsonUtils.writeWithDefaultPrettyPrinter(definitionMap);
    }

    private WorkflowTemplateDTO getSharedWorkflowTemplate(String id) {
        SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

        if (sharedTemplate.getTemplate() == null) {
            throw new IllegalStateException("Shared template is not available");
        }

        TemplateFiles templateFiles = readTemplate(readSharedTemplateData(sharedTemplate));

        return toWorkflowTemplateDTO(
            id, templateFiles.workflowJson, JsonUtils.read(templateFiles.templateJson, WorkflowTemplateFile.class));
    }

    private byte[] readSharedTemplateData(SharedTemplate sharedTemplate) {
        try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
            return inputStream.readAllBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to import shared project", e);
        }
    }

    private WorkflowTemplateDTO toWorkflowTemplateDTO(
        String id, String definition, WorkflowTemplateFile workflowTemplateFile) {

        Workflow workflow = new Workflow(definition, Workflow.Format.JSON);

        List<ComponentDefinition> componentDefinitions = componentDefinitionHelper.getComponentDefinitions(workflow);

        List<String> categories = CollectionUtils.isEmpty(workflowTemplateFile.categories())
            ? List.of("other") : workflowTemplateFile.categories();

        return new WorkflowTemplateDTO(
            workflowTemplateFile.authorName(), workflowTemplateFile.authorEmail(), workflowTemplateFile.authorRole(),
            workflowTemplateFile.authorSocialLinks(), categories, componentDefinitions,
            workflowTemplateFile.description(), id, workflowTemplateFile.lastModifiedDate(),
            workflowTemplateFile.projectVersion(), publicUrl,
            ComponentDefinitionHelper.toWorkflowDTO(workflow, componentDefinitions));
    }

    private WorkflowTemplateDTO toWorkflowTemplateDTO(WorkflowTemplate workflowTemplate) {
        Workflow workflow = new Workflow(String.valueOf(workflowTemplate.workflowDefinition()), Workflow.Format.JSON);

        WorkflowTemplateAuthor author = workflowTemplate.author();

        List<ComponentDefinition> componentDefinitions = componentDefinitionHelper.getComponentDefinitions(workflow);

        return new WorkflowTemplateDTO(
            author == null ? "" : author.name(), author == null ? "" : author.email(),
            author == null ? "" : author.role(), author == null ? "" : author.socialLinks(),
            toCategories(workflowTemplate.category()), componentDefinitions, workflowTemplate.description(),
            workflowTemplate.slug(), null, null, publicUrl,
            ComponentDefinitionHelper.toWorkflowDTO(workflow, componentDefinitions));
    }

    private WorkflowTemplateDTO toWorkflowTemplateDTO(WorkflowTemplateSummary workflowTemplateSummary) {
        Workflow workflow = new Workflow(
            JsonUtils.write(
                Map.of(
                    "label", workflowTemplateSummary.title(), "description",
                    workflowTemplateSummary.description() == null ? "" : workflowTemplateSummary.description())),
            Workflow.Format.JSON);

        return new WorkflowTemplateDTO(
            "", "", "", "", toCategories(workflowTemplateSummary.category()),
            componentDefinitionHelper.getComponentDefinitions(workflowTemplateSummary.components()),
            workflowTemplateSummary.description(), workflowTemplateSummary.slug(), null, null, publicUrl,
            ComponentDefinitionHelper.toWorkflowDTO(workflow, List.of()));
    }

    private static List<String> toCategories(String category) {
        return category == null || category.isBlank() ? List.of("other") : List.of(category);
    }

    private TemplateFiles readTemplate(byte[] data) {
        try {
            String templateJson = null;
            String workflowJson = null;

            for (BoundedZipReader.Entry entry : boundedZipReader.read(data)) {
                String name = entry.name();

                if ("template.json".equals(name)) {
                    templateJson = new String(entry.data(), StandardCharsets.UTF_8);
                } else if (name.startsWith("workflow-") && name.endsWith(".json")) {
                    workflowJson = new String(entry.data(), StandardCharsets.UTF_8);
                }
            }

            if (templateJson == null || workflowJson == null) {
                throw new RuntimeException("Missing files in a shared workflow file");
            }

            return new TemplateFiles(templateJson, workflowJson);
        } catch (IOException e) {
            throw new RuntimeException("Failed to import shared workflow", e);
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException(e.getMessage(), e, ProjectErrorType.INVALID_PROJECT_FILE);
        }
    }

    static String toJsonDefinition(String definition) {
        String trimmedDefinition = StringUtils.trimToEmpty(definition);

        if (trimmedDefinition.isEmpty()) {
            throw new ConfigurationException(
                "The workflow definition is empty.", ProjectErrorType.INVALID_WORKFLOW_DEFINITION);
        }

        try {
            if (trimmedDefinition.startsWith("{")) {
                JsonUtils.readTree(trimmedDefinition);

                return definition;
            }

            Map<String, Object> workflowMap = Objects.requireNonNull(
                YAML_MAPPER.readValue(trimmedDefinition, new TypeReference<>() {}));

            return JsonUtils.write(workflowMap);
        } catch (RuntimeException e) {
            throw new ConfigurationException(
                "The workflow definition is not valid JSON or YAML.", ProjectErrorType.INVALID_WORKFLOW_DEFINITION);
        }
    }

    private record TemplateFiles(String templateJson, String workflowJson) {
    }
}
