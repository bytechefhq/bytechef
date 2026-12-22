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
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.dto.WorkflowTemplateDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreator;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.allowlist.AllowedComponentUtils;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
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
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowValidationResult;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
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
import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.type.TypeReference;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ProjectWorkflowFacadeImpl implements ProjectWorkflowFacade {

    private static final Logger log = LoggerFactory.getLogger(ProjectWorkflowFacadeImpl.class);

    private static final String DEVELOPMENT = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";

    private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

    private final BoundedZipReader boundedZipReader;
    private final ComponentDefinitionHelper componentDefinitionHelper;
    private final ComponentDefinitionService componentDefinitionService;
    private final EnvironmentService environmentService;
    private final PreBuiltTemplateService preBuiltTemplateService;
    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final List<ProjectContentContributor> projectContentContributors;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;
    private final ProjectWorkflowCreator projectWorkflowCreator;
    private final ProjectWorkflowService projectWorkflowService;
    private final String publicUrl;
    private final SharedTemplateFileStorage sharedTemplateFileStorage;
    private final SharedTemplateService sharedTemplateService;
    private final WorkflowCacheManager workflowCacheManager;
    private final WorkflowFacade workflowFacade;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final ObjectProvider<WorkflowKindChecker> workflowKindCheckerProvider;
    private final ObjectProvider<WorkflowNodeTestOutputFacade> workflowNodeTestOutputFacadeProvider;
    private final ObjectProvider<WorkflowTestConfigurationFacade> workflowTestConfigurationFacadeProvider;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final List<WorkflowUpdateGuard> workflowUpdateGuards;
    private final ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider;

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
        ProjectWorkflowCreator projectWorkflowCreator, ComponentDefinitionService componentDefinitionService,
        ObjectProvider<WorkflowKindChecker> workflowKindCheckerProvider,
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        List<ProjectContentContributor> projectContentContributors,
        List<WorkflowUpdateGuard> workflowUpdateGuards) {

        this.boundedZipReader = BoundedZipReader.of(applicationProperties);
        this.componentDefinitionHelper = componentDefinitionHelper;
        this.componentDefinitionService = componentDefinitionService;
        this.preBuiltTemplateService = preBuiltTemplateService;
        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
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
        this.projectWorkflowCreator = projectWorkflowCreator;
        this.workflowKindCheckerProvider = workflowKindCheckerProvider;
        this.workflowUpdateGuards = workflowUpdateGuards;
        this.workflowValidatorFacadeProvider = workflowValidatorFacadeProvider;
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_CREATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "workflowId", value = "#result?.workflowId")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'WORKFLOW_CREATE', " + DEVELOPMENT + ")")
    public ProjectWorkflow addWorkflow(long projectId, String definition) {
        checkNotCodeProject(projectId);

        return projectWorkflowCreator.addWorkflow(projectId, toJsonDefinition(definition));
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public WorkflowApplyResultDTO applyWorkflow(
        String workflowId, String definition, int version, @Nullable WorkflowKind kind, long environmentId,
        @Nullable Set<String> allowedComponentNames) {

        if (allowedComponentNames != null) {
            checkAllowedComponents(definition, allowedComponentNames);
        }

        checkDraft(workflowId);

        Workflow currentWorkflow = workflowService.getWorkflow(workflowId);

        if (currentWorkflow.getVersion() != version) {
            throw createVersionConflictException(workflowId, version, currentWorkflow.getVersion());
        }

        List<String> warnings = validateBeforeApply(definition, workflowId, environmentId);

        WorkflowKindChecker workflowKindChecker = kind == null ? null : getWorkflowKindChecker(kind);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                new WorkflowCacheRollbackSynchronization(workflowId));
        }

        ProjectWorkflowDTO projectWorkflowDTO;

        try {
            projectWorkflowDTO = updateWorkflow(workflowId, definition, version);
        } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
            Workflow concurrentWorkflow = workflowService.getWorkflow(workflowId);

            throw createVersionConflictException(workflowId, version, concurrentWorkflow.getVersion());
        }

        if (workflowKindChecker != null) {
            checkKind(workflowKindChecker, workflowId);
        }

        return new WorkflowApplyResultDTO(projectWorkflowDTO, warnings);
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public void checkDraft(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);
        Project project = projectService.getProject(projectWorkflow.getProjectId());

        if (projectWorkflow.getProjectVersion() == project.getLastProjectVersion()) {
            return;
        }

        String draftWorkflowId = projectWorkflowService.getLastWorkflowId(projectWorkflow.getUuidAsString());

        throw new WorkflowApplyException(
            WorkflowApplyException.Reason.NOT_DRAFT,
            ("Workflow %s belongs to published version %d of project %d and cannot be edited; edit the DRAFT " +
                "workflow %s instead").formatted(
                    workflowId, projectWorkflow.getProjectVersion(), projectWorkflow.getProjectId(), draftWorkflowId));
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_UNSHARED, data = {
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_DELETE', " + DEVELOPMENT + ")")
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
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_DELETE', " + DEVELOPMENT + ")")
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
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'WORKFLOW_CREATE', " + DEVELOPMENT + ") and "
        + "hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_VIEW', " + DEVELOPMENT + ")")
    public String duplicateWorkflow(long projectId, String workflowId) {
        checkAccessible(workflowId);
        checkNotCodeProject(projectId);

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
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_EXPORTED, data = {
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    public Workflow exportWorkflow(String workflowId) {
        return workflowService.getWorkflow(workflowId);
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_SHARED, data = {
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void exportSharedWorkflow(String workflowId, String description) {
        checkAccessible(workflowId);

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

            ZipEntry workflowZipEntry = new ZipEntry(String.format("workflow-%s.json", projectWorkflow.getUuid()));

            zipOutputStream.putNextEntry(workflowZipEntry);

            Workflow workflow = workflowService.getWorkflow(workflowId);

            String definition = workflow.getDefinition();

            zipOutputStream.write(definition.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            ZipEntry templateZipEntry = new ZipEntry("template.json");

            zipOutputStream.putNextEntry(templateZipEntry);

            String templateJson = JsonUtils.write(new Template(description, projectWorkflow.getProjectVersion()));

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            byte[] zipBytes = byteArrayOutputStream.toByteArray();

            String fileName = "workflow_" + projectWorkflow.getUuid() + ".zip";

            FileEntry fileEntry = sharedTemplateFileStorage.storeFileContent(
                fileName, new ByteArrayInputStream(zipBytes));

            sharedTemplateService.save(projectWorkflow.getUuid(), fileEntry);
        } catch (IOException e) {
            throw new RuntimeException("Failed to export shared workflow", e);
        }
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

    private void checkNotCodeProject(long projectId) {
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier == null) {
            return;
        }

        Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(projectId);

        if (codeWorkflowInfo.isPresent()) {
            throw new ConfigurationException(
                "Project id=%s is a code project. Its workflows come from its source, so add the workflow there"
                    .formatted(projectId),
                ProjectWorkflowErrorType.CODE_PROJECT_WORKFLOW);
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
    @PreAuthorize("hasPermission(#projectWorkflowId, 'ProjectWorkflow', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public ProjectWorkflowDTO getProjectWorkflow(long projectWorkflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getProjectWorkflow(projectWorkflowId);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(projectWorkflow.getWorkflowId());

        return new ProjectWorkflowDTO(workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public ProjectWorkflowDTO getProjectWorkflow(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(workflowId);

        return new ProjectWorkflowDTO(workflowDTO, projectWorkflow, workflowFacade.hasSseStreamResponse(workflowDTO));
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public long getWorkflowProjectId(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        return projectWorkflow.getProjectId();
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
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
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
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
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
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

                    Template template = JsonUtils.read(templateFiles.templateJson, Template.class);

                    sharedWorkflowDTO = new SharedWorkflowDTO(
                        template.description, true, template.projectVersion, publicUrl);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to import shared project", e);
                }
            }
        }

        return sharedWorkflowDTO;
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowTemplateDTO getWorkflowTemplate(String id, boolean sharedWorkflow) {
        if (!sharedWorkflow) {
            return toWorkflowTemplateDTO(preBuiltTemplateService.getWorkflowTemplate(id));
        }

        SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

        if (sharedTemplate.getTemplate() == null) {
            throw new IllegalStateException("Shared template is not available");
        }

        byte[] data;

        try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
            data = inputStream.readAllBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to import shared project", e);
        }

        TemplateFiles templateFiles = readTemplate(data);

        Template template = JsonUtils.read(templateFiles.templateJson, Template.class);

        Workflow workflow = new Workflow(templateFiles.workflowJson, Workflow.Format.JSON);

        List<ComponentDefinition> componentDefinitions = componentDefinitionHelper.getComponentDefinitions(
            workflow);

        List<String> categories = template.categories == null || template.categories.isEmpty()
            ? List.of("other") : template.categories;

        return new WorkflowTemplateDTO(
            template.authorName, template.authorEmail, template.authorRole, template.authorSocialLinks,
            categories, componentDefinitions, template.description, id, template.lastModifiedDate,
            template.projectVersion, publicUrl,
            ComponentDefinitionHelper.toWorkflowDTO(workflow, componentDefinitions));
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public SampleOutputSaveResult saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId) {

        WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade = workflowNodeTestOutputFacadeProvider.getObject();

        return workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
            workflowId, workflowNodeName, sampleOutput, environmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void saveWorkflowTestConnection(
        String workflowId, String workflowNodeName, String connectionKey, long connectionId, long environmentId) {

        WorkflowTestConfigurationFacade workflowTestConfigurationFacade =
            workflowTestConfigurationFacadeProvider.getObject();

        workflowTestConfigurationFacade.saveWorkflowTestConfigurationConnection(
            workflowId, workflowNodeName, connectionKey, connectionId, environmentId);
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_TEMPLATE_IMPORTED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "templateId", value = "#id"),
        @AuditData(key = "sharedWorkflow", value = "#sharedWorkflow"),
        @AuditData(key = "projectWorkflowId", value = "#result")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'WORKFLOW_CREATE', " + DEVELOPMENT + ")")
    public long importWorkflowTemplate(long projectId, String id, boolean sharedWorkflow) {
        if (!sharedWorkflow) {
            WorkflowTemplate workflowTemplate = preBuiltTemplateService.getWorkflowTemplate(id);

            ProjectWorkflow projectWorkflow = addWorkflow(
                projectId, workflowTemplate.workflowDefinition()
                    .toString());

            return projectWorkflow.getId();
        }

        SharedTemplate sharedTemplate = sharedTemplateService.getSharedTemplate(UUID.fromString(id));

        byte[] data;

        try (InputStream inputStream = sharedTemplateFileStorage.getInputStream(sharedTemplate.getTemplate())) {
            data = inputStream.readAllBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to import shared project", e);
        }

        TemplateFiles templateFiles = readTemplate(data);

        ProjectWorkflow projectWorkflow = addWorkflow(projectId, templateFiles.workflowJson);

        return projectWorkflow.getId();
    }

    @Override
    @Audited(event = ProjectWorkflowAuditEvents.WORKFLOW_VERSION_RESTORED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectVersion", value = "#projectVersion"),
        @AuditData(key = "workflowUuid", value = "#workflowUuid")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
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
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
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

    private void checkAllowedComponents(String definition, Set<String> allowedComponentNames) {
        List<String> disallowedComponentNames = AllowedComponentUtils.getDisallowedComponentNames(
            definition, allowedComponentNames,
            this::isConnectionRequired);

        if (!disallowedComponentNames.isEmpty()) {
            throw new WorkflowApplyException(
                WorkflowApplyException.Reason.DISALLOWED_COMPONENTS,
                AllowedComponentUtils.getNotAllowedMessage(disallowedComponentNames), disallowedComponentNames);
        }
    }

    private boolean isConnectionRequired(String componentName) {
        Optional<ComponentDefinition> componentDefinitionOptional = componentDefinitionService.fetchComponentDefinition(
            componentName, null);

        return componentDefinitionOptional.map(ComponentDefinition::isConnectionRequired)
            .orElse(false);
    }

    private static WorkflowApplyException createVersionConflictException(
        String workflowId, int version, int currentVersion) {

        return new WorkflowApplyException(
            WorkflowApplyException.Reason.VERSION_CONFLICT,
            ("Workflow %s was modified after version %d was read (current version %d), so nothing was written. " +
                "Call getWorkflow to re-read it, re-apply your changes to the current definition and retry " +
                "updateWorkflow with the current version.").formatted(workflowId, version, currentVersion));
    }

    private static void checkKind(WorkflowKindChecker workflowKindChecker, String workflowId) {
        CallableWorkflowCheck callableWorkflowCheck = workflowKindChecker.check(workflowId);

        if (callableWorkflowCheck.callable()) {
            return;
        }

        List<String> problems = callableWorkflowCheck.problems();

        throw new WorkflowApplyException(
            WorkflowApplyException.Reason.KIND,
            "Nothing was saved: workflow %s is not a %s workflow: %s".formatted(
                workflowId, workflowKindChecker.kind(), String.join("; ", problems)),
            problems);
    }

    private WorkflowKindChecker getWorkflowKindChecker(WorkflowKind kind) {
        return workflowKindCheckerProvider.orderedStream()
            .filter(workflowKindChecker -> workflowKindChecker.kind() == kind)
            .findFirst()
            .orElseThrow(() -> new WorkflowApplyException(
                WorkflowApplyException.Reason.KIND,
                "Workflow kind %s is not available on this server".formatted(kind)));
    }

    private List<String> validateBeforeApply(String definition, String workflowId, long environmentId) {
        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return List.of();
        }

        WorkflowValidationResult workflowValidationResult = workflowValidatorFacade.validateWorkflow(
            definition, workflowId, environmentId);

        List<String> savingErrors = workflowValidationResult.savingErrors();

        if (!savingErrors.isEmpty()) {
            throw new WorkflowApplyException(
                WorkflowApplyException.Reason.VALIDATION,
                "Nothing was saved: the workflow definition has " + savingErrors.size() + " validation error(s). " +
                    "Fix every one of them and save the complete definition again.\n- " +
                    String.join("\n- ", savingErrors),
                savingErrors);
        }

        List<String> warnings = new ArrayList<>(workflowValidationResult.warnings());

        warnings.addAll(workflowValidationResult.errors());

        return warnings;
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

    private record Template(
        String authorName, String authorRole, String authorEmail, String authorSocialLinks, List<String> categories,
        String description, Instant lastModifiedDate, Integer projectVersion) {

        public Template(String description, int lastProjectVersion) {
            this(null, null, null, null, Collections.emptyList(), description, Instant.now(), lastProjectVersion);
        }
    }

    private record TemplateFiles(String templateJson, String workflowJson) {
    }

    private final class WorkflowCacheRollbackSynchronization implements TransactionSynchronization {

        private final String workflowId;

        private WorkflowCacheRollbackSynchronization(String workflowId) {
            this.workflowId = workflowId;
        }

        @Override
        public void afterCompletion(int status) {
            if (status == STATUS_ROLLED_BACK) {
                workflowService.refreshCache(workflowId);
            }
        }
    }
}
