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

package com.bytechef.automation.datasync.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.WorkspaceConnection;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.datasync.audit.DataSyncAuditEvents;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.dto.DataSyncDeploymentDTO;
import com.bytechef.automation.datasync.dto.DataSyncElementChangeDTO;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.dto.DataSyncVersionDTO;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.service.DataSyncElementService;
import com.bytechef.automation.datasync.service.DataSyncService;
import com.bytechef.automation.datasync.util.DataSyncExportUtils;
import com.bytechef.automation.datasync.util.DataSyncExportUtils.ExportedDataSync;
import com.bytechef.automation.datasync.util.DataSyncExportUtils.ExportedElement;
import com.bytechef.automation.datasync.util.DataSyncWorkflowUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
public class DataSyncFacadeImpl implements DataSyncFacade {

    private static final Logger log = LoggerFactory.getLogger(DataSyncFacadeImpl.class);

    private static final String DESTINATION_FIELD_PROPERTY_NAME = "mappings[0].destinationField";
    private static final int MAX_NAME_LENGTH = 64;
    private static final String SOURCE_FIELD_PROPERTY_NAME = "mappings[0].sourceField";

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionService connectionService;
    private final DataSyncElementService dataSyncElementService;
    private final DataSyncService dataSyncService;
    private final Evaluator evaluator;
    private final JobService jobService;
    private final PrincipalJobService principalJobService;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers;
    private final TriggerScheduler triggerScheduler;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final WorkspaceConnectionService workspaceConnectionService;

    @SuppressFBWarnings("EI2")
    public DataSyncFacadeImpl(
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        DataSyncElementService dataSyncElementService, DataSyncService dataSyncService, Evaluator evaluator,
        JobService jobService, PrincipalJobService principalJobService,
        ProjectDeploymentFacade projectDeploymentFacade, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        ProjectVisibilityFilter projectVisibilityFilter, ProjectWorkflowService projectWorkflowService,
        TriggerScheduler triggerScheduler,
        ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        WorkspaceConnectionService workspaceConnectionService) {

        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.componentDefinitionService = componentDefinitionService;
        this.connectionService = connectionService;
        this.dataSyncElementService = dataSyncElementService;
        this.dataSyncService = dataSyncService;
        this.evaluator = evaluator;
        this.jobService = jobService;
        this.principalJobService = principalJobService;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
        this.projectWorkflowService = projectWorkflowService;
        this.triggerScheduler = triggerScheduler;
        this.workflowConnectionAccessResolvers = workflowConnectionAccessResolvers;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workspaceConnectionService = workspaceConnectionService;
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_CREATED, data = {
        @AuditData(key = "dataSyncId", value = "#result?.dataSync?.id"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "projectId", value = "#result?.projectId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_CREATE') and " +
        "(#projectId == null or hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE'))")
    @Transactional
    public DataSyncDTO createDataSync(
        String title, @Nullable String description, long workspaceId, @Nullable Long projectId) {

        Objects.requireNonNull(title, "title");

        ProjectDataSync projectDataSync = createDataSync(title, description, workspaceId, projectId, title);

        regenerateAndSaveWorkflow(projectDataSync.dataSync(), projectDataSync.projectId());

        return toDataSyncDTO(projectDataSync.dataSync(), projectDataSync.projectId());
    }

    private ProjectDataSync createDataSync(
        String title, @Nullable String description, long workspaceId, @Nullable Long projectId, String baseName) {

        String name = uniqueName(slugify(baseName), workspaceId);

        Project project = projectId == null
            ? createDataSyncProject(title, description, workspaceId)
            : getWorkspaceProject(projectId, workspaceId);

        DataSync dataSync = new DataSync();

        dataSync.setName(name);
        dataSync.setTitle(title);
        dataSync.setDescription(description);
        dataSync.setWorkspaceId(project.getWorkspaceId());
        dataSync.setTriggerType(TriggerType.MANUAL);

        Workflow workflow = workflowService.create(
            JsonUtils.write(Map.of("label", name, "tasks", List.of())), Workflow.Format.JSON,
            Workflow.SourceType.JDBC);

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            project.getId(), project.getLastProjectVersion(), workflow.getId(), ProjectWorkflowType.DATA_SYNC);

        dataSync.setProjectWorkflowUuid(projectWorkflow.getUuid());

        DataSync createdDataSync;

        try {
            createdDataSync = dataSyncService.create(dataSync);
        } catch (DuplicateKeyException duplicateKeyException) {
            throw new ConfigurationException(
                "A Data Sync named '" + name + "' already exists in workspace " + workspaceId, duplicateKeyException,
                DataSyncErrorType.NAME_ALREADY_EXISTS);
        }

        return new ProjectDataSync(createdDataSync, project.getId());
    }

    private Project createDataSyncProject(String title, @Nullable String description, long workspaceId) {
        Project project = new Project();

        project.setName(uniqueProjectName(title, workspaceId));
        project.setDescription(description);
        project.setWorkspaceId(workspaceId);

        return projectService.create(project);
    }

    private Project getWorkspaceProject(long projectId, long workspaceId) {
        Project project = projectService.getProject(projectId);

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        if (!Objects.equals(project.getWorkspaceId(), workspaceId) || !ownedProjectIds.isEmpty()) {
            throw new IllegalArgumentException(
                "Project " + projectId + " is not available in workspace " + workspaceId);
        }

        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier != null) {
            Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(
                projectId);

            if (codeWorkflowInfo.isPresent()) {
                throw new ConfigurationException(
                    "Project " + projectId + " is defined by code and cannot hold a Data Sync",
                    DataSyncErrorType.CODE_WORKFLOW_PROJECT);
            }
        }

        return project;
    }

    private String uniqueProjectName(String title, long workspaceId) {
        Set<String> projectNames = projectService.getProjects(null, null, null, null, null, workspaceId)
            .stream()
            .map(Project::getName)
            .collect(Collectors.toSet());

        if (!projectNames.contains(title)) {
            return title;
        }

        int suffix = 2;

        while (projectNames.contains(title + " (" + suffix + ")")) {
            suffix++;
        }

        return title + " (" + suffix + ")";
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_UPDATED, data = {
        @AuditData(key = "dataSyncId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    @Transactional
    public DataSyncDTO updateDataSync(long id, @Nullable String title, @Nullable String description) {
        DataSync dataSync = dataSyncService.getDataSync(id);

        if (title != null) {
            dataSync.setTitle(title);
        }

        if (description != null) {
            dataSync.setDescription(description);
        }

        DataSync updatedDataSync = dataSyncService.update(dataSync);

        regenerateAndSaveWorkflow(updatedDataSync);

        return toDataSyncDTO(updatedDataSync);
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_DELETED, data = {
        @AuditData(key = "dataSyncId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_DELETE')")
    @Transactional
    public void deleteDataSync(long id) {
        DataSync dataSync = dataSyncService.getDataSync(id);

        long projectId = dataSyncService.getProjectId(dataSync);

        if (isEnabledInAnyDeployment(dataSync, projectId)) {
            throw new ConfigurationException(
                "Data Sync " + id + " cannot be deleted while it is enabled in a deployment",
                DataSyncErrorType.DATA_SYNC_HAS_DEPLOYMENTS);
        }

        List<ProjectWorkflow> dataSyncProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectId, String.valueOf(dataSync.getProjectWorkflowUuid()));

        dataSyncService.delete(id);

        List<String> deletedWorkflowIds = new ArrayList<>();

        for (ProjectWorkflow dataSyncProjectWorkflow : dataSyncProjectWorkflows) {
            String workflowId = dataSyncProjectWorkflow.getWorkflowId();

            projectWorkflowService.delete(
                dataSyncProjectWorkflow.getProjectId(), dataSyncProjectWorkflow.getProjectVersion(), workflowId);

            for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
                workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
            }

            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
                .getWorkflowProjectDeploymentWorkflows(workflowId)) {

                projectDeploymentWorkflowService.delete(projectDeploymentWorkflow.getId());
            }

            workflowService.delete(workflowId);

            deletedWorkflowIds.add(workflowId);
        }

        workflowTestConfigurationService.delete(deletedWorkflowIds);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'PROJECT_DELETE')")
    @Transactional
    public void deleteProjectDataSyncs(long projectId) {
        for (DataSync projectDataSync : dataSyncService.getProjectDataSyncs(projectId)) {
            dataSyncService.delete(projectDataSync.getId());
        }
    }

    private boolean isEnabledInAnyDeployment(DataSync dataSync, long projectId) {
        for (ProjectDeployment projectDeployment : projectDeploymentService.getAllProjectDeployments(projectId)) {
            Optional<String> dataSyncWorkflowIdOptional = fetchDataSyncWorkflowId(dataSync, projectDeployment.getId());

            if (dataSyncWorkflowIdOptional.isEmpty()) {
                continue;
            }

            boolean enabled = dataSyncDeploymentWorkflows(projectDeployment.getId(), dataSyncWorkflowIdOptional.get())
                .stream()
                .anyMatch(ProjectDeploymentWorkflow::isEnabled);

            if (enabled) {
                return true;
            }
        }

        return false;
    }

    private Optional<String> fetchDataSyncWorkflowId(DataSync dataSync, long projectDeploymentId) {
        return projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeploymentId, String.valueOf(dataSync.getProjectWorkflowUuid()));
    }

    private List<ProjectDeploymentWorkflow> dataSyncDeploymentWorkflows(
        long projectDeploymentId, String dataSyncWorkflowId) {

        return projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId)
            .stream()
            .filter(projectDeploymentWorkflow -> dataSyncWorkflowId.equals(projectDeploymentWorkflow.getWorkflowId()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_VIEW')")
    @Transactional(readOnly = true)
    public DataSyncDTO getDataSync(long id) {
        return toDataSyncDTO(dataSyncService.getDataSync(id));
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_VIEW')")
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<DataSyncDTO> getDataSyncs(long workspaceId) {
        return workspaceDataSyncs(workspaceId)
            .stream()
            .map(projectDataSync -> toDataSyncDTO(projectDataSync.dataSync(), projectDataSync.projectId()))
            .toList();
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_UPDATED, data = {
        @AuditData(key = "dataSyncId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    @Transactional
    public void updateDataSyncTrigger(long id, TriggerType triggerType, @Nullable Map<String, ?> triggerParameters) {
        DataSync dataSync = dataSyncService.getDataSync(id);

        dataSync.setTriggerType(triggerType);
        dataSync.setTriggerParameters(triggerType == TriggerType.MANUAL ? null : triggerParameters);

        regenerateAndSaveWorkflow(dataSyncService.update(dataSync));
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_ELEMENT_SET, data = {
        @AuditData(key = "dataSyncId", value = "#id"),
        @AuditData(key = "dataSyncElementId", value = "#result?.id"),
        @AuditData(key = "kind", value = "#kind")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    @Transactional
    public DataSyncElement setDataSyncElement(
        long id, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId) {

        DataSyncElementChangeDTO dataSyncElementChangeDTO = changeDataSyncElement(
            id, kind, componentName, componentVersion, operationName, parameters, connectionId, true);

        return dataSyncElementChangeDTO.element();
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_ELEMENT_SET, data = {
        @AuditData(key = "dataSyncId", value = "#id"),
        @AuditData(key = "dataSyncElementId", value = "#result?.element?.id"),
        @AuditData(key = "kind", value = "#kind")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    @Transactional
    public DataSyncElementChangeDTO setDataSyncElement(
        long id, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId, boolean deleteMapping) {

        return changeDataSyncElement(
            id, kind, componentName, componentVersion, operationName, parameters, connectionId, deleteMapping);
    }

    private DataSyncElementChangeDTO changeDataSyncElement(
        long id, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId, boolean deleteMapping) {

        DataSync dataSync = dataSyncService.getDataSyncForUpdate(id);

        if (kind == Kind.PROCESSOR
            && !DataSyncWorkflowUtils.isFieldMapper(componentName, componentVersion, operationName)) {
            throw new ConfigurationException(
                "The processor of a Data Sync must be dataStreamProcessor/v1/fieldMapper",
                DataSyncErrorType.PROCESSOR_NOT_FIELD_MAPPER);
        }

        validateElementConnection(dataSync, componentName, connectionId);

        List<DataSyncElement> elements = dataSyncElementService.getByDataSyncId(id);

        Optional<DataSyncElement> existing = elements.stream()
            .filter(element -> element.getKind() == kind)
            .findFirst();

        checkChangedConnectionEnvironment(
            existing.map(DataSyncElement::getConnectionId)
                .orElse(null),
            connectionId);

        boolean sideComponentChanged = kind != Kind.PROCESSOR && existing
            .map(element -> !Objects.equals(element.getComponentName(), componentName)
                || element.getComponentVersion() != componentVersion
                || !Objects.equals(element.getOperationName(), operationName))
            .orElse(true);

        Optional<DataSyncElement> deletedProcessor = elements.stream()
            .filter(element -> sideComponentChanged && element.getKind() == Kind.PROCESSOR)
            .findFirst();

        int deletedMappingCount = deletedProcessor.map(DataSyncFacadeImpl::countMappings)
            .orElse(0);

        if (deletedMappingCount > 0 && !deleteMapping) {
            throw new ConfigurationException(
                "Changing the %s operation deletes the field mapping of Data Sync %d (%d mapped field(s))".formatted(
                    kind, id, deletedMappingCount),
                DataSyncErrorType.MAPPING_DELETION_NOT_ALLOWED);
        }

        DataSyncElement element = existing.orElseGet(() -> new DataSyncElement(id, kind));

        element.setComponentName(componentName);
        element.setComponentVersion(componentVersion);
        element.setOperationName(operationName);
        element.setParameters(parameters);
        element.setConnectionId(connectionId);

        DataSyncElement savedElement = existing.isPresent()
            ? dataSyncElementService.update(element)
            : dataSyncElementService.create(element);

        deletedProcessor.ifPresent(processor -> dataSyncElementService.delete(processor.getId()));

        regenerateAndSaveWorkflow(dataSync);

        return new DataSyncElementChangeDTO(savedElement, deletedMappingCount > 0);
    }

    private static int countMappings(DataSyncElement processor) {
        Map<String, ?> parameters = processor.getParameters();

        return parameters.get("mappings") instanceof List<?> mappings ? mappings.size() : 0;
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_ELEMENT_UPDATED, data = {
        @AuditData(key = "dataSyncElementId", value = "#elementId")
    })
    @PreAuthorize("hasPermission(#elementId, 'DataSyncElement', 'DATA_SYNC_EDIT')")
    @Transactional
    public void updateDataSyncElement(
        long elementId, @Nullable Map<String, ?> parameters, @Nullable Long connectionId) {

        DataSyncElement currentElement = dataSyncElementService.getDataSyncElement(elementId);

        DataSync dataSync = dataSyncService.getDataSyncForUpdate(currentElement.getDataSyncId());

        DataSyncElement element = dataSyncElementService.getDataSyncElement(elementId);

        validateElementConnection(dataSync, element.getComponentName(), connectionId);
        checkChangedConnectionEnvironment(element.getConnectionId(), connectionId);

        element.setParameters(parameters);
        element.setConnectionId(connectionId);

        dataSyncElementService.update(element);

        regenerateAndSaveWorkflow(dataSync);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_VIEW')")
    public List<DataSyncFieldDTO> getDataSyncElementFields(long id, Kind kind) {
        if (kind == Kind.PROCESSOR) {
            throw new IllegalArgumentException("Only the source and the destination of a Data Sync have fields");
        }

        DataSync dataSync = dataSyncService.getDataSync(id);

        DataSyncElement element = getSideElement(
            "Data Sync '" + dataSync.getTitle() + "'", dataSyncElementService.getByDataSyncId(id), kind);

        Long connectionId = element.getConnectionId();

        if (connectionId != null) {
            checkConnectionEnvironment(connectionId);
        }

        Project project = projectService.getProject(dataSyncService.getProjectId(dataSync));

        ProjectWorkflow draftProjectWorkflow = draftProjectWorkflow(dataSync, project);

        String workflowId = draftProjectWorkflow.getWorkflowId();

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTask workflowTask = workflow.getTask(DataSyncWorkflowUtils.TASK_NODE_NAME);

        String nodeName = DataSyncWorkflowUtils.nodeName(kind);

        List<Option> options = clusterElementDefinitionFacade.executeOptions(
            DataSyncElement.PROCESSOR_COMPONENT_NAME, DataSyncElement.PROCESSOR_COMPONENT_VERSION,
            DataSyncElement.PROCESSOR_OPERATION_NAME,
            kind == Kind.SOURCE ? SOURCE_FIELD_PROPERTY_NAME : DESTINATION_FIELD_PROPERTY_NAME, Map.of(),
            workflowTask.getExtensions(), List.of(), "", null,
            connectionId == null ? Map.of() : Map.of(nodeName, connectionId),
            Map.of(nodeName, evaluator.evaluate(element.getParameters(), Map.of())), workflowId);

        return options.stream()
            .filter(option -> StringUtils.isNotBlank(Objects.toString(option.getValue(), null)))
            .map(option -> new DataSyncFieldDTO(String.valueOf(option.getValue()), option.getLabel()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'DATA_SYNC_PUBLISH')")
    @Transactional
    public void prepareProjectPublish(long projectId) {
        for (DataSync dataSync : dataSyncService.getProjectDataSyncs(projectId)) {
            validateForPublish(dataSync);

            regenerateAndSaveWorkflow(dataSync, projectId);
        }
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public boolean isProjectPublishable(long projectId) {
        for (DataSync dataSync : dataSyncService.getProjectDataSyncs(projectId)) {
            try {
                validateForPublish(dataSync);
            } catch (ConfigurationException configurationException) {
                log.warn(
                    "Project id={} is not publishable: {}", projectId, configurationException.getMessage());

                return false;
            }
        }

        return true;
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_VIEW')")
    @Transactional(readOnly = true)
    public List<DataSyncVersionDTO> getDataSyncVersions(long id) {
        DataSync dataSync = dataSyncService.getDataSync(id);
        Project project = projectService.getProject(dataSyncService.getProjectId(dataSync));

        return project.getProjectVersions()
            .stream()
            .sorted(Comparator.comparingInt(ProjectVersion::getVersion)
                .reversed())
            .map(projectVersion -> new DataSyncVersionDTO(
                projectVersion.getVersion(), projectVersion.getDescription(), projectVersion.getPublishedDate(),
                String.valueOf(projectVersion.getStatus())))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_VIEW')")
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<DataSyncDeploymentDTO> getDataSyncDeployments(long workspaceId) {
        List<DataSyncDeploymentDTO> dataSyncDeploymentDTOs = new ArrayList<>();

        for (ProjectDataSync projectDataSync : workspaceDataSyncs(workspaceId)) {
            DataSync dataSync = projectDataSync.dataSync();
            long projectId = projectDataSync.projectId();

            for (ProjectDeployment projectDeployment : projectDeploymentService.getAllProjectDeployments(projectId)) {
                Optional<String> dataSyncWorkflowIdOptional = fetchDataSyncWorkflowId(
                    dataSync, projectDeployment.getId());

                if (dataSyncWorkflowIdOptional.isEmpty()) {
                    continue;
                }

                String dataSyncWorkflowId = dataSyncWorkflowIdOptional.get();

                List<ProjectDeploymentWorkflow> dataSyncDeploymentWorkflows = dataSyncDeploymentWorkflows(
                    projectDeployment.getId(), dataSyncWorkflowId);

                if (dataSyncDeploymentWorkflows.isEmpty()) {
                    continue;
                }

                dataSyncDeploymentDTOs.add(
                    toDeploymentDTO(
                        dataSync, projectId, projectDeployment, dataSyncWorkflowId, dataSyncDeploymentWorkflows));
            }
        }

        return dataSyncDeploymentDTOs;
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    public long runDataSyncDeployment(long id, long projectDeploymentId) {
        DataSync dataSync = dataSyncService.getDataSync(id);

        String dataSyncWorkflowId = fetchDataSyncWorkflowId(dataSync, projectDeploymentId)
            .orElseThrow(() -> new ConfigurationException(
                "Deployment " + projectDeploymentId + " does not deploy Data Sync '" + dataSync.getTitle() + "'",
                DataSyncErrorType.DEPLOYMENT_NOT_OWNED));

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        if (!projectDeployment.isEnabled()) {
            throw new ConfigurationException(
                "Deployment " + projectDeploymentId + " is disabled", DataSyncErrorType.DEPLOYMENT_DISABLED);
        }

        boolean dataSyncEnabled = dataSyncDeploymentWorkflows(projectDeploymentId, dataSyncWorkflowId)
            .stream()
            .anyMatch(ProjectDeploymentWorkflow::isEnabled);

        if (!dataSyncEnabled) {
            throw new ConfigurationException(
                "Data Sync '" + dataSync.getTitle() + "' is disabled in deployment " + projectDeploymentId,
                DataSyncErrorType.DEPLOYMENT_DISABLED);
        }

        return projectDeploymentFacade.createProjectDeploymentWorkflowJob(projectDeploymentId, dataSyncWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_CREATE') and " +
        "hasPermission(#targetProjectId, 'Project', 'WORKFLOW_CREATE')")
    @Transactional
    public List<DataSyncDTO> copyProjectDataSyncs(long sourceProjectId, long targetProjectId, long workspaceId) {
        getWorkspaceProject(sourceProjectId, workspaceId);

        List<DataSyncDTO> copiedDataSyncDTOs = new ArrayList<>();

        for (DataSync sourceDataSync : dataSyncService.getProjectDataSyncs(sourceProjectId)) {
            ProjectDataSync projectDataSync = createDataSync(
                sourceDataSync.getTitle(), sourceDataSync.getDescription(), workspaceId, targetProjectId,
                sourceDataSync.getName());

            DataSync copiedDataSync = projectDataSync.dataSync();

            copiedDataSync.setTriggerType(sourceDataSync.getTriggerType());
            copiedDataSync.setTriggerParameters(sourceDataSync.getTriggerParameters());

            DataSync updatedDataSync = dataSyncService.update(copiedDataSync);

            for (DataSyncElement sourceElement : dataSyncElementService.getByDataSyncId(sourceDataSync.getId())) {
                DataSyncElement element = new DataSyncElement(updatedDataSync.getId(), sourceElement.getKind());

                element.setComponentName(sourceElement.getComponentName());
                element.setComponentVersion(sourceElement.getComponentVersion());
                element.setOperationName(sourceElement.getOperationName());
                element.setParameters(sourceElement.getParameters());
                element.setConnectionId(sourceElement.getConnectionId());

                dataSyncElementService.create(element);
            }

            regenerateAndSaveWorkflow(updatedDataSync, projectDataSync.projectId());

            copiedDataSyncDTOs.add(toDataSyncDTO(updatedDataSync, projectDataSync.projectId()));
        }

        return copiedDataSyncDTOs;
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_VIEW')")
    @Transactional(readOnly = true)
    public String exportDataSync(long id) {
        return DataSyncExportUtils.write(
            dataSyncService.getDataSync(id), dataSyncElementService.getByDataSyncId(id));
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_IMPORTED, data = {
        @AuditData(key = "dataSyncId", value = "#result?.dataSync?.id"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "projectId", value = "#result?.projectId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_CREATE') and " +
        "(#projectId == null or hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE'))")
    @Transactional
    public DataSyncDTO importDataSync(long workspaceId, String json, @Nullable Long projectId) {
        ExportedDataSync exportedDataSync = DataSyncExportUtils.read(json);

        String exportedName = exportedDataSync.name();

        ProjectDataSync projectDataSync = createDataSync(
            exportedDataSync.title(), exportedDataSync.description(), workspaceId, projectId,
            exportedName == null || exportedName.isBlank() ? exportedDataSync.title() : exportedName);

        DataSync dataSync = projectDataSync.dataSync();

        applyExportedTrigger(dataSync, exportedDataSync);

        DataSync updatedDataSync = dataSyncService.update(dataSync);

        for (ExportedElement exportedElement : exportedDataSync.elements()) {
            DataSyncElement element = new DataSyncElement(updatedDataSync.getId(), exportedElement.kind());

            applyExportedElement(element, exportedElement);

            dataSyncElementService.create(element);
        }

        regenerateAndSaveWorkflow(updatedDataSync, projectDataSync.projectId());

        return toDataSyncDTO(updatedDataSync, projectDataSync.projectId());
    }

    @Override
    @Audited(event = DataSyncAuditEvents.DATA_SYNC_UPDATED, data = {
        @AuditData(key = "dataSyncId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')")
    @Transactional
    public DataSyncDTO updateDataSyncFromExport(long id, String json) {
        ExportedDataSync exportedDataSync = DataSyncExportUtils.read(json);

        DataSync dataSync = dataSyncService.getDataSync(id);

        dataSync.setTitle(exportedDataSync.title());
        dataSync.setDescription(exportedDataSync.description());

        applyExportedTrigger(dataSync, exportedDataSync);

        DataSync updatedDataSync = dataSyncService.update(dataSync);

        Map<Kind, DataSyncElement> existingElements = dataSyncElementService.getByDataSyncId(id)
            .stream()
            .collect(Collectors.toMap(DataSyncElement::getKind, element -> element));

        for (ExportedElement exportedElement : exportedDataSync.elements()) {
            DataSyncElement existingElement = existingElements.remove(exportedElement.kind());

            if (existingElement == null) {
                DataSyncElement element = new DataSyncElement(id, exportedElement.kind());

                applyExportedElement(element, exportedElement);

                dataSyncElementService.create(element);

                continue;
            }

            Long connectionId = isSameOperation(existingElement, exportedElement)
                ? existingElement.getConnectionId()
                : null;

            applyExportedElement(existingElement, exportedElement);

            existingElement.setConnectionId(connectionId);

            dataSyncElementService.update(existingElement);
        }

        for (DataSyncElement unmatchedElement : existingElements.values()) {
            dataSyncElementService.delete(unmatchedElement.getId());
        }

        regenerateAndSaveWorkflow(updatedDataSync);

        return toDataSyncDTO(dataSyncService.getDataSync(id));
    }

    private static void applyExportedTrigger(DataSync dataSync, ExportedDataSync exportedDataSync) {
        TriggerType triggerType = exportedDataSync.triggerType();

        dataSync.setTriggerType(triggerType);
        dataSync.setTriggerParameters(triggerType == TriggerType.MANUAL ? null : exportedDataSync.triggerParameters());
    }

    private static void applyExportedElement(DataSyncElement element, ExportedElement exportedElement) {
        element.setComponentName(exportedElement.componentName());
        element.setComponentVersion(exportedElement.componentVersion());
        element.setOperationName(exportedElement.operationName());
        element.setParameters(exportedElement.parameters());
    }

    private static boolean isSameOperation(DataSyncElement element, ExportedElement exportedElement) {
        return Objects.equals(element.getComponentName(), exportedElement.componentName())
            && element.getComponentVersion() == exportedElement.componentVersion()
            && Objects.equals(element.getOperationName(), exportedElement.operationName());
    }

    private void validateForPublish(DataSync dataSync) {
        String dataSyncLabel = "Data Sync '" + dataSync.getTitle() + "'";

        List<DataSyncElement> elements = dataSyncElementService.getByDataSyncId(dataSync.getId());

        DataSyncElement source = getSideElement(dataSyncLabel, elements, Kind.SOURCE);
        DataSyncElement destination = getSideElement(dataSyncLabel, elements, Kind.DESTINATION);

        for (DataSyncElement element : List.of(source, destination)) {
            ComponentDefinition componentDefinition = componentDefinitionService
                .fetchComponentDefinition(element.getComponentName(), element.getComponentVersion())
                .orElseThrow(() -> new ConfigurationException(
                    "Element " + element.getKind() + " of " + dataSyncLabel + " uses component " +
                        element.getComponentName() + "/v" + element.getComponentVersion() + ", which is not available.",
                    DataSyncErrorType.ELEMENT_COMPONENT_MISSING));

            if (element.getConnectionId() == null && componentDefinition.isConnectionRequired()) {
                throw new ConfigurationException(
                    "Element " + element.getKind() + " of " + dataSyncLabel + " needs a connection.",
                    DataSyncErrorType.ELEMENT_CONNECTION_MISSING);
            }
        }

        if (dataSync.getTriggerType() == TriggerType.SCHEDULE) {
            String expression = MapUtils.getString(
                dataSync.getTriggerParameters(), DataSyncWorkflowUtils.TRIGGER_PARAMETER_EXPRESSION, "");

            if (expression.isBlank()) {
                throw new ConfigurationException(
                    dataSyncLabel + " is scheduled but has no cron expression.",
                    DataSyncErrorType.SCHEDULE_EXPRESSION_MISSING);
            }

            String timezone = MapUtils.getString(
                dataSync.getTriggerParameters(), DataSyncWorkflowUtils.TRIGGER_PARAMETER_TIMEZONE,
                DataSyncWorkflowUtils.DEFAULT_TIMEZONE);

            try {
                triggerScheduler.validateScheduleTrigger("0 " + expression, timezone);
            } catch (IllegalArgumentException exception) {
                throw new ConfigurationException(
                    dataSyncLabel + " cannot be scheduled (cron expression '" + expression + "'): " +
                        exception.getMessage(),
                    DataSyncErrorType.SCHEDULE_EXPRESSION_INVALID);
            }
        }
    }

    private static DataSyncElement getSideElement(String dataSyncLabel, List<DataSyncElement> elements, Kind kind) {
        boolean source = kind == Kind.SOURCE;

        return elements.stream()
            .filter(element -> element.getKind() == kind)
            .findFirst()
            .orElseThrow(() -> new ConfigurationException(
                dataSyncLabel + (source ? " has no source." : " has no destination."),
                source ? DataSyncErrorType.SOURCE_MISSING : DataSyncErrorType.DESTINATION_MISSING));
    }

    private DataSyncDeploymentDTO toDeploymentDTO(
        DataSync dataSync, long projectId, ProjectDeployment projectDeployment, String dataSyncWorkflowId,
        List<ProjectDeploymentWorkflow> dataSyncDeploymentWorkflows) {

        return new DataSyncDeploymentDTO(
            projectDeployment.getId(), projectDeployment.getName(), dataSync.getId(), dataSync.getTitle(), projectId,
            (int) projectDeployment.getEnvironmentId(), projectDeployment.isEnabled(),
            projectDeployment.getProjectVersion(), dataSyncWorkflowId, getDeployedTriggerType(dataSyncWorkflowId),
            getLastExecutionDate(projectDeployment.getId(), dataSyncDeploymentWorkflows));
    }

    private TriggerType getDeployedTriggerType(String dataSyncWorkflowId) {
        Workflow workflow = workflowService.getWorkflow(dataSyncWorkflowId);

        boolean scheduled = WorkflowTrigger.of(workflow)
            .stream()
            .map(WorkflowTrigger::getType)
            .anyMatch(DataSyncWorkflowUtils.SCHEDULE_CRON_TRIGGER_TYPE::equals);

        return scheduled ? TriggerType.SCHEDULE : TriggerType.MANUAL;
    }

    private @Nullable Instant getLastExecutionDate(
        long projectDeploymentId, List<ProjectDeploymentWorkflow> dataSyncDeploymentWorkflows) {

        List<String> workflowIds = dataSyncDeploymentWorkflows.stream()
            .map(ProjectDeploymentWorkflow::getWorkflowId)
            .toList();

        if (workflowIds.isEmpty()) {
            return null;
        }

        return principalJobService.fetchLastWorkflowJobId(projectDeploymentId, workflowIds, PlatformType.AUTOMATION)
            .map(jobId -> {
                Job job = jobService.getJob(jobId);

                return job.getEndDate();
            })
            .orElse(null);
    }

    private void regenerateAndSaveWorkflow(DataSync dataSync) {
        regenerateAndSaveWorkflow(dataSync, dataSyncService.getProjectId(dataSync));
    }

    private void regenerateAndSaveWorkflow(DataSync dataSync, long projectId) {
        ProjectWorkflow draftProjectWorkflow = draftProjectWorkflow(dataSync, projectService.getProject(projectId));

        String workflowId = draftProjectWorkflow.getWorkflowId();
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<DataSyncElement> elements = dataSyncElementService.getByDataSyncId(dataSync.getId());

        String definition = DataSyncWorkflowUtils.generate(dataSync, elements);

        workflowService.update(workflowId, definition, workflow.getVersion());

        syncTestConnections(workflowId, elements);
    }

    private void syncTestConnections(String workflowId, List<DataSyncElement> elements) {
        Map<Kind, Connection> connections = new EnumMap<>(Kind.class);

        for (DataSyncElement element : elements) {
            Long connectionId = element.getConnectionId();

            if (connectionId != null) {
                connectionService.fetchConnection(connectionId)
                    .ifPresent(connection -> connections.put(element.getKind(), connection));
            }
        }

        for (Environment environment : Environment.values()) {
            for (Kind kind : Kind.values()) {
                String connectionKey = DataSyncWorkflowUtils.nodeName(kind);
                Connection connection = connections.get(kind);

                if (connection == null || connection.getEnvironmentId() != environment.ordinal()) {
                    removeTestConnection(workflowId, connectionKey, environment);
                } else {
                    workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
                        workflowId, DataSyncWorkflowUtils.TASK_NODE_NAME, connectionKey, connection.getId(), false,
                        environment.ordinal());
                }
            }
        }
    }

    private void checkChangedConnectionEnvironment(@Nullable Long currentConnectionId, @Nullable Long connectionId) {
        if (connectionId != null && !connectionId.equals(currentConnectionId)) {
            checkConnectionEnvironment(connectionId);
        }
    }

    private void checkConnectionEnvironment(long connectionId) {
        Optional<Environment> apiKeyEnvironment = ApiKeyBoundPrincipal.fetchCurrentEnvironment();

        if (apiKeyEnvironment.isEmpty()) {
            return;
        }

        Environment environment = apiKeyEnvironment.get();

        Connection connection = connectionService.getConnection(connectionId);

        int connectionEnvironmentId = (int) connection.getEnvironmentId();

        if (connectionEnvironmentId != environment.ordinal()) {
            throw new AccessDeniedException(
                "Connection %d belongs to the %s environment, but this API key belongs to %s".formatted(
                    connectionId, Environment.values()[connectionEnvironmentId], environment));
        }
    }

    private void validateElementConnection(DataSync dataSync, String componentName, @Nullable Long connectionId) {
        if (connectionId == null) {
            return;
        }

        Project project = projectService.getProject(dataSyncService.getProjectId(dataSync));

        List<WorkspaceConnection> workspaceConnections = workspaceConnectionService.getWorkspaceConnections(
            project.getWorkspaceId());

        boolean inWorkspace = workspaceConnections.stream()
            .anyMatch(workspaceConnection -> Objects.equals(workspaceConnection.getConnectionId(), connectionId));

        if (!inWorkspace) {
            throw new ConfigurationException(
                "Connection " + connectionId + " does not belong to the workspace of Data Sync " + dataSync.getId(),
                DataSyncErrorType.CONNECTION_NOT_IN_WORKSPACE);
        }

        Connection connection = connectionService.getConnection(connectionId);

        ProjectWorkflow draftProjectWorkflow = draftProjectWorkflow(dataSync, project);

        String workflowId = draftProjectWorkflow.getWorkflowId();
        long environmentId = connection.getEnvironmentId();

        ConnectionAccess connectionAccess = workflowConnectionAccessResolvers.orderedStream()
            .map(resolver -> resolver.resolveConnectionAccess(workflowId, connectionId, environmentId))
            .filter(curConnectionAccess -> curConnectionAccess != ConnectionAccess.ABSTAIN)
            .findFirst()
            .orElse(ConnectionAccess.DENIED);

        if (connectionAccess != ConnectionAccess.GRANTED) {
            throw new AccessDeniedException(
                "Connection %d cannot be used by Data Sync %d".formatted(connectionId, dataSync.getId()));
        }

        if (!Objects.equals(connection.getComponentName(), componentName)) {
            throw new ConfigurationException(
                "Connection " + connectionId + " belongs to component '" + connection.getComponentName() +
                    "', not '" + componentName + "'",
                DataSyncErrorType.CONNECTION_COMPONENT_MISMATCH);
        }
    }

    private void removeTestConnection(String workflowId, String connectionKey, Environment environment) {
        boolean present = workflowTestConfigurationService
            .fetchWorkflowTestConfiguration(workflowId, environment.ordinal())
            .map(WorkflowTestConfiguration::getConnections)
            .stream()
            .flatMap(List::stream)
            .anyMatch(connection -> DataSyncWorkflowUtils.TASK_NODE_NAME.equals(connection.getWorkflowNodeName())
                && connectionKey.equals(connection.getWorkflowConnectionKey()));

        if (present) {
            workflowTestConfigurationService.deleteWorkflowTestConfigurationConnection(
                workflowId, DataSyncWorkflowUtils.TASK_NODE_NAME, connectionKey, environment.ordinal());
        }
    }

    private ProjectWorkflow draftProjectWorkflow(DataSync dataSync, Project project) {
        return projectWorkflowService
            .fetchProjectWorkflow(
                project.getId(), project.getLastProjectVersion(), String.valueOf(dataSync.getProjectWorkflowUuid()))
            .orElseThrow(() -> new IllegalStateException(
                "Data Sync " + dataSync.getId() + " has no workflow in project " + project.getId() + " version "
                    + project.getLastProjectVersion()));
    }

    private DataSyncDTO toDataSyncDTO(DataSync dataSync) {
        return toDataSyncDTO(dataSync, dataSyncService.getProjectId(dataSync));
    }

    private DataSyncDTO toDataSyncDTO(DataSync dataSync, long projectId) {
        List<DataSyncElement> elements = dataSyncElementService.getByDataSyncId(dataSync.getId());

        Project project = projectService.getProject(projectId);

        ProjectWorkflow draftProjectWorkflow = draftProjectWorkflow(dataSync, project);

        Workflow draftWorkflow = workflowService.getWorkflow(draftProjectWorkflow.getWorkflowId());

        Instant lastModifiedDate = draftWorkflow.getLastModifiedDate();

        if (lastModifiedDate == null) {
            lastModifiedDate = dataSync.getLastModifiedDate();
        }

        return new DataSyncDTO(
            dataSync, projectId, elements, getLastPublishedVersion(dataSync, project), lastModifiedDate,
            draftWorkflow.getId());
    }

    private int getLastPublishedVersion(DataSync dataSync, Project project) {
        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        if (lastPublishedProjectVersion == null) {
            return 0;
        }

        int lastPublishedVersion = lastPublishedProjectVersion.getVersion();

        return projectWorkflowService
            .fetchProjectWorkflow(
                project.getId(), lastPublishedVersion, String.valueOf(dataSync.getProjectWorkflowUuid()))
            .map(projectWorkflow -> lastPublishedVersion)
            .orElse(0);
    }

    private List<ProjectDataSync> workspaceDataSyncs(long workspaceId) {
        List<DataSync> dataSyncs = dataSyncService.getDataSyncs(workspaceId);

        if (dataSyncs.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> projectIds = dataSyncService.getProjectIds(dataSyncs);

        Set<Long> visibleProjectIds = getVisibleProjectIds(projectIds.values());

        return dataSyncs.stream()
            .filter(dataSync -> visibleProjectIds.contains(projectIds.get(dataSync.getId())))
            .map(dataSync -> new ProjectDataSync(dataSync, projectIds.get(dataSync.getId())))
            .toList();
    }

    private Set<Long> getVisibleProjectIds(Collection<Long> projectIds) {
        List<Long> distinctProjectIds = projectIds.stream()
            .distinct()
            .toList();

        return new HashSet<>(
            projectVisibilityFilter.visibleProjectIds(projectService.getProjects(distinctProjectIds)));
    }

    private static String slugify(String title) {
        if (title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }

        String lower = title.toLowerCase(Locale.ROOT);
        String collapsed = lower.replaceAll("[^a-z0-9_-]+", "-");
        String trimmed = collapsed.replaceAll("^-+|-+$", "");

        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(
                "title '" + title + "' produces an empty slug; use letters, digits, hyphens, or underscores");
        }

        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
    }

    private String uniqueName(String baseName, Long workspaceId) {
        Set<String> existingNames = dataSyncService.getDataSyncs(workspaceId)
            .stream()
            .map(DataSync::getName)
            .collect(Collectors.toSet());

        if (!existingNames.contains(baseName)) {
            return baseName;
        }

        for (int suffix = 2;; suffix++) {
            String suffixText = "-" + suffix;
            String truncatedBase = baseName.length() > MAX_NAME_LENGTH - suffixText.length()
                ? baseName.substring(0, MAX_NAME_LENGTH - suffixText.length())
                : baseName;
            String candidate = truncatedBase + suffixText;

            if (!existingNames.contains(candidate)) {
                return candidate;
            }
        }
    }

    private record ProjectDataSync(DataSync dataSync, long projectId) {
    }
}
