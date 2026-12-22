/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.TemplateArchiveService;
import com.bytechef.ee.automation.configuration.audit.OrganizationTemplateAuditEvents;
import com.bytechef.ee.automation.configuration.audit.OrganizationTemplateAuditMapper;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import com.bytechef.ee.automation.configuration.exception.OrganizationTemplateErrorType;
import com.bytechef.ee.automation.configuration.service.OrganizationTemplateService;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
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
public class OrganizationTemplateFacadeImpl implements OrganizationTemplateFacade {

    private static final int MAX_NAME_LENGTH = 256;

    private final OrganizationTemplateService organizationTemplateService;
    private final PermissionService permissionService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final TemplateArchiveService templateArchiveService;
    private final WorkspaceService workspaceService;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateFacadeImpl(
        OrganizationTemplateService organizationTemplateService, PermissionService permissionService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        TemplateArchiveService templateArchiveService, WorkspaceService workspaceService) {

        this.organizationTemplateService = organizationTemplateService;
        this.permissionService = permissionService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.templateArchiveService = templateArchiveService;
        this.workspaceService = workspaceService;
    }

    @Override
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    @Transactional(readOnly = true)
    public @Nullable OrganizationTemplateDTO fetchOrganizationTemplateBySource(
        TemplateType type, long projectId, @Nullable String workflowUuid) {

        UUID sourceWorkflowUuid = null;

        if (type == TemplateType.WORKFLOW) {
            sourceWorkflowUuid = toUuid(workflowUuid).orElse(null);

            if (sourceWorkflowUuid == null) {
                return null;
            }
        }

        return organizationTemplateService.fetchBySource(type, projectId, sourceWorkflowUuid)
            .map(organizationTemplate -> toOrganizationTemplateDTOs(List.of(organizationTemplate)))
            .map(List::getFirst)
            .orElse(null);
    }

    @Override
    @PreAuthorize("isAuthenticated() and isPlatformUser() and !isApiKeyBound()")
    @Transactional(readOnly = true)
    public OrganizationTemplateDTO getOrganizationTemplate(String uuid) {
        List<OrganizationTemplateDTO> organizationTemplateDTOs = toOrganizationTemplateDTOs(
            List.of(findOrganizationTemplate(uuid)));

        return organizationTemplateDTOs.getFirst();
    }

    @Override
    @PreAuthorize("isAuthenticated() and isPlatformUser() and !isApiKeyBound()")
    @Transactional(readOnly = true)
    public List<OrganizationTemplateDTO> getOrganizationTemplates(
        TemplateType type, @Nullable String query, @Nullable String category) {

        List<OrganizationTemplate> organizationTemplates = organizationTemplateService.getOrganizationTemplates(type)
            .stream()
            .filter(organizationTemplate -> matchesQuery(organizationTemplate, query))
            .filter(organizationTemplate -> matchesCategory(organizationTemplate, category))
            .toList();

        return toOrganizationTemplateDTOs(organizationTemplates);
    }

    @Override
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    @Transactional(readOnly = true)
    public @Nullable String getPublishRefusalReason(TemplateType type, long projectId, @Nullable String workflowUuid) {
        return checkPublishable(type, projectId, workflowUuid)
            .map(PublishRefusal::message)
            .orElse(null);
    }

    @Override
    @Audited(event = OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, data = {
        @AuditData(key = "templateUuid", value = "#result"),
        @AuditData(key = "type", value = "'PROJECT'"),
        @AuditData(key = "sourceProjectId", value = "#projectId")
    })
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    public String publishProject(long projectId, String name, String description, List<String> categories) {
        return publish(TemplateType.PROJECT, projectId, null, name, description, categories);
    }

    @Override
    @Audited(event = OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, data = {
        @AuditData(key = "templateUuid", value = "#result"),
        @AuditData(key = "type", value = "'WORKFLOW'"),
        @AuditData(key = "sourceProjectId", value = "#projectId")
    })
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    public String publishWorkflow(
        long projectId, String workflowUuid, String name, String description, List<String> categories) {

        return publish(TemplateType.WORKFLOW, projectId, workflowUuid, name, description, categories);
    }

    @Override
    @Audited(
        event = OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_REPUBLISHED,
        mapper = OrganizationTemplateAuditMapper.class)
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    public void republishOrganizationTemplate(String uuid) {
        OrganizationTemplate organizationTemplate = findOrganizationTemplate(uuid);

        Project project = fetchSourceProject(organizationTemplate).orElseThrow(
            OrganizationTemplateFacadeImpl::createSourceNotFoundException);

        int projectVersion = fetchLastPublishedVersion(project).orElseThrow(
            () -> toConfigurationException(createNotPublishedRefusal()));

        UUID sourceWorkflowUuid = organizationTemplate.getSourceWorkflowUuid();

        if (organizationTemplate.getType() == TemplateType.WORKFLOW) {
            List<ProjectWorkflow> projectWorkflows = getProjectWorkflows(project.getId(), sourceWorkflowUuid);

            if (!containsVersion(projectWorkflows, projectVersion)) {
                throw createSourceNotFoundException();
            }
        }

        replaceSnapshot(
            organizationTemplate, projectVersion,
            createPublishableArchive(
                organizationTemplate.getType(), project.getId(), projectVersion, sourceWorkflowUuid,
                organizationTemplate.getDescription()));
    }

    @Override
    @Audited(
        event = OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UNPUBLISHED,
        mapper = OrganizationTemplateAuditMapper.class)
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    public void unpublishOrganizationTemplate(String uuid) {
        OrganizationTemplate organizationTemplate = findOrganizationTemplate(uuid);

        changeOrganizationTemplate(() -> organizationTemplateService.delete(organizationTemplate.getId()));
    }

    @Override
    @Audited(
        event = OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UPDATED,
        mapper = OrganizationTemplateAuditMapper.class)
    @PreAuthorize("isTenantAdmin() and !isApiKeyBound()")
    public void updateOrganizationTemplate(String uuid, String name, String description, List<String> categories) {
        validateDetails(name, description);

        OrganizationTemplate organizationTemplate = findOrganizationTemplate(uuid);

        updateDetails(organizationTemplate, name, description, categories);
    }

    private static void changeOrganizationTemplate(Runnable change) {
        try {
            change.run();
        } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
            throw new ConfigurationException(
                "Someone else has just changed or unpublished this template. Reload the page and try again",
                optimisticLockingFailureException, OrganizationTemplateErrorType.CHANGED_CONCURRENTLY);
        }
    }

    private static Optional<PublishRefusal> checkCodeWorkflows(
        TemplateType type, TemplateArchiveDTO templateArchiveDTO) {

        if (templateArchiveDTO.contentOutsideCodeWorkflowSource()) {
            return Optional.of(
                new PublishRefusal(
                    "This code workflow project also contains agents or workflows that a template cannot include",
                    OrganizationTemplateErrorType.CODE_WORKFLOW_WITH_OTHER_CONTENT));
        }

        if (!templateArchiveDTO.codeWorkflowSourceMissing()) {
            return Optional.empty();
        }

        if (type == TemplateType.WORKFLOW) {
            return Optional.of(
                new PublishRefusal(
                    "A code workflow can only be published together with its whole project",
                    OrganizationTemplateErrorType.CODE_WORKFLOW_WITHOUT_PROJECT));
        }

        return Optional.of(
            new PublishRefusal(
                "This project contains code workflows whose source cannot be included in a template",
                OrganizationTemplateErrorType.CODE_WORKFLOW_SOURCE_MISSING));
    }

    private Optional<PublishRefusal> checkPublishable(
        TemplateType type, long projectId, @Nullable String workflowUuid) {

        Optional<PublishRefusal> sourceRefusal = checkSource(type, projectId, workflowUuid);

        if (sourceRefusal.isPresent()) {
            return sourceRefusal;
        }

        TemplateArchiveDTO templateArchiveDTO = createArchive(
            type, projectId, getLastPublishedVersion(projectId), toUuid(workflowUuid).orElse(null), null);

        return checkCodeWorkflows(type, templateArchiveDTO);
    }

    private Optional<PublishRefusal> checkSource(
        TemplateType type, long projectId, @Nullable String workflowUuid) {

        Project project = projectService.fetchProject(projectId)
            .orElse(null);

        if (project == null) {
            return Optional.of(
                new PublishRefusal(
                    "Project id=%s not found".formatted(projectId), OrganizationTemplateErrorType.SOURCE_NOT_FOUND));
        }

        List<ProjectWorkflow> projectWorkflows = List.of();

        if (type == TemplateType.WORKFLOW) {
            projectWorkflows = getProjectWorkflows(projectId, toUuid(workflowUuid).orElse(null));

            if (containsGeneratedWorkflow(projectWorkflows)) {
                return Optional.of(
                    new PublishRefusal(
                        "Only regular workflows can be published as templates",
                        OrganizationTemplateErrorType.WORKFLOW_NOT_REGULAR));
            }
        }

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        if (lastPublishedProjectVersion == null) {
            return Optional.of(createNotPublishedRefusal());
        }

        if (type == TemplateType.WORKFLOW &&
            !containsVersion(projectWorkflows, lastPublishedProjectVersion.getVersion())) {

            return Optional.of(
                new PublishRefusal(
                    "Publish the project first: this workflow is not in its last published version",
                    OrganizationTemplateErrorType.WORKFLOW_NOT_PUBLISHED));
        }

        return Optional.empty();
    }

    private static boolean containsGeneratedWorkflow(List<ProjectWorkflow> projectWorkflows) {
        return projectWorkflows.stream()
            .anyMatch(projectWorkflow -> projectWorkflow.getType() != ProjectWorkflowType.WORKFLOW);
    }

    private static boolean containsVersion(List<ProjectWorkflow> projectWorkflows, int projectVersion) {
        return projectWorkflows.stream()
            .anyMatch(projectWorkflow -> projectWorkflow.getProjectVersion() == projectVersion);
    }

    private TemplateArchiveDTO createArchive(
        TemplateType type, long projectId, int projectVersion, @Nullable UUID workflowUuid,
        @Nullable String description) {

        if (type == TemplateType.PROJECT) {
            return templateArchiveService.createProjectArchive(projectId, projectVersion, description);
        }

        return templateArchiveService.createWorkflowArchive(
            projectId, projectVersion, String.valueOf(workflowUuid), description);
    }

    private static NotFoundException createNotFoundException(String uuid) {
        return new NotFoundException(
            "Organization template uuid=%s not found".formatted(uuid),
            ProjectErrorType.ORGANIZATION_TEMPLATE_NOT_FOUND);
    }

    private static PublishRefusal createNotPublishedRefusal() {
        return new PublishRefusal(
            "Publish the project first: it has no published version",
            OrganizationTemplateErrorType.PROJECT_NOT_PUBLISHED);
    }

    private String createOrganizationTemplate(OrganizationTemplate organizationTemplate, byte[] data) {
        try {
            OrganizationTemplate createdOrganizationTemplate = organizationTemplateService.create(
                organizationTemplate, data);

            return String.valueOf(createdOrganizationTemplate.getUuid());
        } catch (DuplicateKeyException duplicateKeyException) {
            throw new ConfigurationException(
                "Someone else has just published this source as a template. Reload the page and publish again to " +
                    "replace it",
                duplicateKeyException, OrganizationTemplateErrorType.SOURCE_ALREADY_PUBLISHED);
        }
    }

    private TemplateArchiveDTO createPublishableArchive(
        TemplateType type, long projectId, int projectVersion, @Nullable UUID workflowUuid,
        @Nullable String description) {

        TemplateArchiveDTO templateArchiveDTO = createArchive(
            type, projectId, projectVersion, workflowUuid, description);

        checkCodeWorkflows(type, templateArchiveDTO)
            .ifPresent(publishRefusal -> {
                throw toConfigurationException(publishRefusal);
            });

        return templateArchiveDTO;
    }

    private static ConfigurationException createSourceNotFoundException() {
        return new ConfigurationException(
            "The source of this template no longer exists", OrganizationTemplateErrorType.SOURCE_NOT_FOUND);
    }

    private static Optional<Integer> fetchLastPublishedVersion(Project project) {
        return Optional.ofNullable(project.getLastPublishedProjectVersion())
            .map(ProjectVersion::getVersion);
    }

    private Optional<Project> fetchSourceProject(OrganizationTemplate organizationTemplate) {
        return Optional.ofNullable(organizationTemplate.getSourceProjectId())
            .flatMap(projectService::fetchProject);
    }

    private OrganizationTemplate findOrganizationTemplate(String uuid) {
        return toUuid(uuid)
            .flatMap(organizationTemplateService::fetchOrganizationTemplate)
            .orElseThrow(() -> createNotFoundException(uuid));
    }

    private int getLastPublishedVersion(long projectId) {
        return projectService.fetchProject(projectId)
            .flatMap(OrganizationTemplateFacadeImpl::fetchLastPublishedVersion)
            .orElseThrow();
    }

    private List<ProjectWorkflow> getProjectWorkflows(long projectId, @Nullable UUID workflowUuid) {
        if (workflowUuid == null) {
            return List.of();
        }

        return projectWorkflowService.getWorkflowUuidProjectWorkflows(workflowUuid.toString())
            .stream()
            .filter(projectWorkflow -> projectWorkflow.getProjectId() == projectId)
            .toList();
    }

    private Sources getSources(List<OrganizationTemplate> organizationTemplates) {
        List<Long> projectIds = organizationTemplates.stream()
            .map(OrganizationTemplate::getSourceProjectId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        if (projectIds.isEmpty()) {
            return new Sources(Map.of(), Set.of(), Map.of());
        }

        Map<Long, Project> projects = projectService.getProjects(projectIds)
            .stream()
            .collect(Collectors.toMap(Project::getId, Function.identity()));

        boolean workflowTemplates = organizationTemplates.stream()
            .anyMatch(organizationTemplate -> organizationTemplate.getType() == TemplateType.WORKFLOW);

        Set<WorkflowKey> workflowKeys = Set.of();

        if (workflowTemplates) {
            workflowKeys = projectWorkflowService.getProjectWorkflows(projectIds)
                .stream()
                .map(projectWorkflow -> new WorkflowKey(
                    projectWorkflow.getProjectId(), projectWorkflow.getProjectVersion(), projectWorkflow.getUuid()))
                .collect(Collectors.toSet());
        }

        Map<Long, String> workspaceNames = workspaceService.getWorkspaces()
            .stream()
            .collect(Collectors.toMap(Workspace::getId, Workspace::getName));

        return new Sources(projects, workflowKeys, workspaceNames);
    }

    private static boolean matchesCategory(OrganizationTemplate organizationTemplate, @Nullable String category) {
        List<String> categories = organizationTemplate.getCategories();

        return StringUtils.isBlank(category) || categories.contains(category);
    }

    private static boolean matchesQuery(OrganizationTemplate organizationTemplate, @Nullable String query) {
        return StringUtils.isBlank(query) || Strings.CI.contains(organizationTemplate.getName(), query) ||
            Strings.CI.contains(organizationTemplate.getDescription(), query);
    }

    private String publish(
        TemplateType type, long projectId, @Nullable String workflowUuid, String name, String description,
        List<String> categories) {

        validateDetails(name, description);

        checkSource(type, projectId, workflowUuid)
            .ifPresent(publishRefusal -> {
                throw toConfigurationException(publishRefusal);
            });

        int projectVersion = getLastPublishedVersion(projectId);

        UUID sourceWorkflowUuid = toUuid(workflowUuid).orElse(null);

        TemplateArchiveDTO templateArchiveDTO = createPublishableArchive(
            type, projectId, projectVersion, sourceWorkflowUuid, description);

        OrganizationTemplate organizationTemplate = organizationTemplateService.fetchBySource(
            type, projectId, sourceWorkflowUuid)
            .orElse(null);

        if (organizationTemplate == null) {
            return createOrganizationTemplate(
                OrganizationTemplate.builder()
                    .type(type)
                    .name(name)
                    .description(description)
                    .categories(categories)
                    .sourceProjectId(projectId)
                    .sourceWorkflowUuid(sourceWorkflowUuid)
                    .sourceProjectVersion(projectVersion)
                    .componentNames(templateArchiveDTO.componentNames())
                    .workflowCount(templateArchiveDTO.workflowCount())
                    .build(),
                templateArchiveDTO.data());
        }

        replaceSnapshot(organizationTemplate, projectVersion, templateArchiveDTO);

        updateDetails(organizationTemplate, name, description, categories);

        return String.valueOf(organizationTemplate.getUuid());
    }

    private void replaceSnapshot(
        OrganizationTemplate organizationTemplate, int projectVersion, TemplateArchiveDTO templateArchiveDTO) {

        changeOrganizationTemplate(
            () -> organizationTemplateService.replaceSnapshot(
                organizationTemplate.getId(), templateArchiveDTO.data(), projectVersion,
                templateArchiveDTO.componentNames(), templateArchiveDTO.workflowCount()));
    }

    private static ConfigurationException toConfigurationException(PublishRefusal publishRefusal) {
        return new ConfigurationException(publishRefusal.message(), publishRefusal.errorType());
    }

    private static OrganizationTemplateDTO toOrganizationTemplateDTO(
        OrganizationTemplate organizationTemplate, Provenance provenance) {

        return new OrganizationTemplateDTO(
            String.valueOf(organizationTemplate.getUuid()), organizationTemplate.getType(),
            organizationTemplate.getName(), organizationTemplate.getDescription(),
            organizationTemplate.getCategories(), organizationTemplate.getComponentNames(),
            organizationTemplate.getWorkflowCount(), provenance.projectId(), provenance.projectName(),
            provenance.workspaceId(), provenance.workspaceName(), provenance.workflowUuid(),
            organizationTemplate.getSourceProjectVersion(), provenance.lastPublishedVersion(),
            provenance.republishable(), organizationTemplate.getSnapshotDate(), provenance.createdBy(),
            organizationTemplate.getLastModifiedDate());
    }

    private List<OrganizationTemplateDTO> toOrganizationTemplateDTOs(List<OrganizationTemplate> organizationTemplates) {
        if (!permissionService.isTenantAdmin()) {
            return organizationTemplates.stream()
                .map(organizationTemplate -> toOrganizationTemplateDTO(organizationTemplate, Provenance.HIDDEN))
                .toList();
        }

        Sources sources = getSources(organizationTemplates);

        return organizationTemplates.stream()
            .map(organizationTemplate -> toOrganizationTemplateDTO(
                organizationTemplate, toProvenance(organizationTemplate, sources)))
            .toList();
    }

    private static Provenance toProvenance(OrganizationTemplate organizationTemplate, Sources sources) {
        String createdBy = organizationTemplate.getCreatedBy();
        UUID sourceWorkflowUuid = organizationTemplate.getSourceWorkflowUuid();

        String workflowUuid = sourceWorkflowUuid == null ? null : sourceWorkflowUuid.toString();

        Long projectId = organizationTemplate.getSourceProjectId();

        Project project = projectId == null ? null : sources.projects()
            .get(projectId);

        if (project == null) {
            return new Provenance(null, null, null, null, workflowUuid, null, false, createdBy);
        }

        Integer lastPublishedVersion = fetchLastPublishedVersion(project).orElse(null);

        boolean republishable = lastPublishedVersion != null;

        if (republishable && organizationTemplate.getType() == TemplateType.WORKFLOW) {
            Set<WorkflowKey> workflowKeys = sources.workflowKeys();

            republishable = workflowKeys.contains(
                new WorkflowKey(projectId, lastPublishedVersion, sourceWorkflowUuid));
        }

        Long workspaceId = project.getWorkspaceId();
        Map<Long, String> workspaceNames = sources.workspaceNames();

        return new Provenance(
            projectId, project.getName(), workspaceId, workspaceNames.get(workspaceId), workflowUuid,
            lastPublishedVersion, republishable, createdBy);
    }

    private static Optional<UUID> toUuid(@Nullable String uuid) {
        if (uuid == null) {
            return Optional.empty();
        }

        try {
            return Optional.of(UUID.fromString(uuid));
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    private void updateDetails(
        OrganizationTemplate organizationTemplate, String name, String description, List<String> categories) {

        changeOrganizationTemplate(
            () -> organizationTemplateService.updateDetails(
                organizationTemplate.getId(), name, description, categories));
    }

    private static void validateDetails(String name, String description) {
        if (StringUtils.isBlank(name)) {
            throw new ConfigurationException("Name is required", OrganizationTemplateErrorType.INVALID_NAME);
        }

        if (name.length() > MAX_NAME_LENGTH) {
            throw new ConfigurationException(
                "Name must not be longer than %s characters".formatted(MAX_NAME_LENGTH),
                OrganizationTemplateErrorType.INVALID_NAME);
        }

        if (StringUtils.isBlank(description)) {
            throw new ConfigurationException(
                "Description is required", OrganizationTemplateErrorType.DESCRIPTION_REQUIRED);
        }
    }

    private record Provenance(
        @Nullable Long projectId, @Nullable String projectName, @Nullable Long workspaceId,
        @Nullable String workspaceName, @Nullable String workflowUuid, @Nullable Integer lastPublishedVersion,
        boolean republishable, @Nullable String createdBy) {

        private static final Provenance HIDDEN = new Provenance(null, null, null, null, null, null, false, null);
    }

    private record PublishRefusal(String message, OrganizationTemplateErrorType errorType) {
    }

    private record Sources(
        Map<Long, Project> projects, Set<WorkflowKey> workflowKeys, Map<Long, String> workspaceNames) {
    }

    private record WorkflowKey(long projectId, int projectVersion, UUID workflowUuid) {
    }
}
