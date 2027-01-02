/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.promotion.contributor.ProjectDeploymentPromotionExtension;
import com.bytechef.ee.automation.promotion.contributor.ProjectDeploymentPromotionExtension.Preview;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectDeploymentPromoter {

    private static final String DATA_TABLE_NAME_PARAM = "table";
    private static final String DATA_TABLE_TYPE_PREFIX = "dataTable/";
    private static final String KNOWLEDGE_BASE_ID_PARAM = "knowledgeBaseId";
    private static final String KNOWLEDGE_BASE_NAME_PARAM = "knowledgeBase";
    private static final String KNOWLEDGE_BASE_TYPE_PREFIX = "knowledgeBase/";
    private static final Logger log = LoggerFactory.getLogger(ProjectDeploymentPromoter.class);

    private final ComponentConnectionFacade componentConnectionFacade;
    private final ConnectionService connectionService;
    private final DeploymentWorkflowChanges deploymentWorkflowChanges;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ObjectProvider<ProjectDeploymentPromotionExtension> projectDeploymentPromotionExtensionsProvider;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentPromoter(
        ComponentConnectionFacade componentConnectionFacade, ConnectionService connectionService,
        DeploymentWorkflowChanges deploymentWorkflowChanges,
        ProjectDeploymentFacade projectDeploymentFacade,
        ObjectProvider<ProjectDeploymentPromotionExtension> projectDeploymentPromotionExtensionsProvider,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.componentConnectionFacade = componentConnectionFacade;
        this.connectionService = connectionService;
        this.deploymentWorkflowChanges = deploymentWorkflowChanges;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentPromotionExtensionsProvider = projectDeploymentPromotionExtensionsProvider;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    public void validatePromotable(long projectId, int projectVersion) {
        Project project = projectService.getProject(projectId);

        if (!project.isPublished()) {
            throw new ConfigurationException(
                "Project id=%s is not published".formatted(projectId),
                ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED);
        }

        if (project.getLastProjectVersion() == projectVersion) {
            throw new ConfigurationException(
                "Project version v=%s cannot be in DRAFT".formatted(projectVersion),
                ProjectDeploymentErrorType.INVALID_PROJECT_VERSION);
        }
    }

    public List<SourceBinding> collectSourceBindings(ProjectDeployment source) {
        Map<String, String> uuidsByWorkflowId = uuidsByWorkflowId(getProjectId(source), source.getProjectVersion());
        List<SourceBinding> sourceBindings = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : getProjectDeploymentWorkflows(source)) {
            Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

            for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
                sourceBindings.add(
                    new SourceBinding(
                        uuidsByWorkflowId.get(projectDeploymentWorkflow.getWorkflowId()), workflow.getLabel(),
                        connection.getWorkflowNodeName(), connection.getWorkflowConnectionKey(),
                        connection.getConnectionId()));
            }
        }

        return sourceBindings;
    }

    public List<String> collectDataTableNames(ProjectDeployment source) {
        WorkflowReferences workflowReferences = collectReferences(source);

        return workflowReferences.dataTableNames();
    }

    public List<Long> collectKnowledgeBaseIds(ProjectDeployment source) {
        WorkflowReferences workflowReferences = collectReferences(source);

        return workflowReferences.knowledgeBaseIds();
    }

    public List<String> collectKnowledgeBaseNames(ProjectDeployment source) {
        WorkflowReferences workflowReferences = collectReferences(source);

        return workflowReferences.knowledgeBaseNames();
    }

    public WorkflowReferences collectReferences(ProjectDeployment source) {
        List<String> workflowIds = getProjectDeploymentWorkflows(source).stream()
            .map(ProjectDeploymentWorkflow::getWorkflowId)
            .toList();

        return collectReferences(
            workflowIds, getExtensionDataTableNames(getProjectId(source), source.getProjectVersion(), source.getId()));
    }

    public WorkflowReferences collectReferences(long projectId, int projectVersion) {
        List<String> workflowIds = projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        return collectReferences(workflowIds, getExtensionDataTableNames(projectId, projectVersion, null));
    }

    public ExistingTargetConnectionMap existingTargetConnectionMap(ProjectDeployment source, ProjectDeployment target) {
        Map<NodeBindingKey, Long> sourceConnectionIdsByNode = connectionIdsByNode(source);
        Map<NodeBindingKey, Long> existingNodeBindings = existingNodeBindings(
            sourceConnectionIdsByNode, connectionIdsByNode(target));

        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();

        for (Map.Entry<NodeBindingKey, Long> entry : sourceConnectionIdsByNode.entrySet()) {
            Long targetConnectionId = existingNodeBindings.get(entry.getKey());

            if (targetConnectionId != null) {
                existingTargetConnectionMap.add(entry.getValue(), targetConnectionId);
            }
        }

        return existingTargetConnectionMap;
    }

    public static String missingConnectionWarning(
        String workflowLabel, List<ComponentConnection> missingConnections, boolean newToTarget) {

        return "Workflow %s needs a connection for %s in the target and was %s".formatted(
            workflowLabel, componentNames(missingConnections), newToTarget ? "added disabled" : "disabled");
    }

    public static String predictedMissingConnectionWarning(
        String workflowLabel, List<ComponentConnection> missingConnections, boolean newToTarget) {

        return "Workflow %s will be %s unless it gets a connection for %s".formatted(
            workflowLabel, newToTarget ? "added disabled" : "disabled", componentNames(missingConnections));
    }

    public List<String> predictMissingConnectionWarnings(
        ProjectDeployment source, @Nullable ProjectDeployment target,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings) {

        Map<String, ProjectWorkflow> sourceProjectWorkflowsByWorkflowId =
            projectWorkflowsByWorkflowId(getProjectId(source), source.getProjectVersion());
        Map<String, ProjectDeploymentWorkflow> targetProjectDeploymentWorkflowsByUuid =
            target == null ? Map.of() : projectDeploymentWorkflowsByUuid(target);
        ConnectionResolver connectionResolver = new ConnectionResolver(
            Map.of(), target == null ? Map.of() : existingNodeBindings(source, target), existingTargetConnectionMap,
            suggestedMappings);

        List<String> warnings = new ArrayList<>();

        for (ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow : getProjectDeploymentWorkflows(source)) {
            ProjectWorkflow sourceProjectWorkflow =
                sourceProjectWorkflowsByWorkflowId.get(sourceProjectDeploymentWorkflow.getWorkflowId());

            if (sourceProjectWorkflow == null) {
                continue;
            }

            String workflowUuid = sourceProjectWorkflow.getUuidAsString();

            ProjectDeploymentWorkflow targetProjectDeploymentWorkflow =
                targetProjectDeploymentWorkflowsByUuid.get(workflowUuid);

            Workflow workflow = workflowService.getWorkflow(sourceProjectWorkflow.getWorkflowId());

            boolean enabled = targetProjectDeploymentWorkflow == null
                ? sourceProjectDeploymentWorkflow.isEnabled() && !requiresInputs(workflow)
                : targetProjectDeploymentWorkflow.isEnabled();

            if (!enabled) {
                continue;
            }

            List<ComponentConnection> missingConnections = missingConnections(
                workflow,
                promotedConnections(
                    workflow, workflowUuid, sourceProjectDeploymentWorkflow, targetProjectDeploymentWorkflow,
                    connectionResolver, new LinkedHashSet<>()));

            if (!missingConnections.isEmpty()) {
                warnings.add(
                    predictedMissingConnectionWarning(
                        workflow.getLabel(), missingConnections, targetProjectDeploymentWorkflow == null));
            }
        }

        return warnings;
    }

    public Preview previewExtensions(
        ProjectDeployment source, Environment targetEnvironment, @Nullable ProjectDeployment target,
        List<PromotionDependency> dependencies) {

        List<PromotionChange> changes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> fingerprints = new ArrayList<>();

        for (ProjectDeploymentPromotionExtension projectDeploymentPromotionExtension : getExtensions()) {
            Preview preview = projectDeploymentPromotionExtension.preview(
                Objects.requireNonNull(source.getId(), "id"), targetEnvironment, getId(target),
                source.getProjectVersion(), dependencies);

            changes.addAll(preview.changes());
            warnings.addAll(preview.warnings());
            fingerprints.addAll(preview.fingerprints());
        }

        return new Preview(changes, warnings, fingerprints);
    }

    public void validateExtensions(
        ProjectDeployment source, Environment targetEnvironment, @Nullable ProjectDeployment target) {

        for (ProjectDeploymentPromotionExtension projectDeploymentPromotionExtension : getExtensions()) {
            projectDeploymentPromotionExtension.validate(
                Objects.requireNonNull(source.getId(), "id"), targetEnvironment, getId(target),
                source.getProjectVersion());
        }
    }

    public List<PromotionChange> predictWorkflowChanges(
        ProjectDeployment source, @Nullable ProjectDeployment target, String projectName) {

        return deploymentWorkflowChanges.predict(
            target, getProjectDeploymentWorkflows(source),
            projectWorkflowsByWorkflowId(getProjectId(source), source.getProjectVersion()), projectName);
    }

    public SyncResult sync(
        ProjectDeployment source, ProjectDeployment target, Map<Long, Long> requestedMappings,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings,
        boolean targetIsNew) {

        long sourceProjectId = getProjectId(source);
        int sourceProjectVersion = source.getProjectVersion();

        Map<String, ProjectWorkflow> sourceProjectWorkflowsByWorkflowId =
            projectWorkflowsByWorkflowId(sourceProjectId, sourceProjectVersion);
        Map<String, ProjectDeploymentWorkflow> targetProjectDeploymentWorkflowsByUuid =
            targetIsNew ? Map.of() : projectDeploymentWorkflowsByUuid(target);
        ConnectionResolver connectionResolver = new ConnectionResolver(
            requestedMappings, targetIsNew ? Map.of() : existingNodeBindings(source, target),
            existingTargetConnectionMap, suggestedMappings);

        Set<Long> unresolvedConnectionIds = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();
        List<ProjectDeploymentWorkflow> syncedProjectDeploymentWorkflows = new ArrayList<>();
        List<ProjectDeploymentWorkflow> sourceProjectDeploymentWorkflows = getProjectDeploymentWorkflows(source);

        for (ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow : sourceProjectDeploymentWorkflows) {
            ProjectWorkflow sourceProjectWorkflow =
                sourceProjectWorkflowsByWorkflowId.get(sourceProjectDeploymentWorkflow.getWorkflowId());

            if (sourceProjectWorkflow == null) {
                Workflow workflow = workflowService.getWorkflow(sourceProjectDeploymentWorkflow.getWorkflowId());

                String warning = "Workflow %s no longer exists in version %s and was skipped".formatted(
                    workflow.getLabel(), sourceProjectVersion);

                log.warn("Promoting project deployment id={}: {}", source.getId(), warning);

                warnings.add(warning);

                continue;
            }

            syncedProjectDeploymentWorkflows.add(
                syncProjectDeploymentWorkflow(
                    target, sourceProjectDeploymentWorkflow, sourceProjectWorkflow,
                    targetProjectDeploymentWorkflowsByUuid.get(sourceProjectWorkflow.getUuidAsString()),
                    connectionResolver, unresolvedConnectionIds, warnings));
        }

        target.setProjectVersion(sourceProjectVersion);

        projectDeploymentFacade.updateProjectDeployment(target, syncedProjectDeploymentWorkflows, List.of());

        return new SyncResult(
            workflowIdMapping(source, target, sourceProjectDeploymentWorkflows),
            new ArrayList<>(unresolvedConnectionIds), warnings);
    }

    private ProjectDeploymentWorkflow syncProjectDeploymentWorkflow(
        ProjectDeployment target, ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow,
        ProjectWorkflow sourceProjectWorkflow, @Nullable ProjectDeploymentWorkflow targetProjectDeploymentWorkflow,
        ConnectionResolver connectionResolver, Set<Long> unresolvedConnectionIds, List<String> warnings) {

        ProjectDeploymentWorkflow syncedProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        syncedProjectDeploymentWorkflow.setProjectDeploymentId(target.getId());
        syncedProjectDeploymentWorkflow.setWorkflowId(sourceProjectWorkflow.getWorkflowId());

        Workflow workflow = workflowService.getWorkflow(sourceProjectWorkflow.getWorkflowId());

        if (targetProjectDeploymentWorkflow != null) {
            syncedProjectDeploymentWorkflow.setEnabled(targetProjectDeploymentWorkflow.isEnabled());
            syncedProjectDeploymentWorkflow.setInputs(targetProjectDeploymentWorkflow.getInputs());
        } else {
            boolean requiresInputs = requiresInputs(workflow);

            syncedProjectDeploymentWorkflow.setEnabled(sourceProjectDeploymentWorkflow.isEnabled() && !requiresInputs);
            syncedProjectDeploymentWorkflow.setInputs(Map.of());

            if (requiresInputs && sourceProjectDeploymentWorkflow.isEnabled()) {
                warnings.add(
                    "Workflow %s needs input values in the target and was added disabled".formatted(
                        workflow.getLabel()));
            }
        }

        List<ProjectDeploymentWorkflowConnection> connections = promotedConnections(
            workflow, sourceProjectWorkflow.getUuidAsString(), sourceProjectDeploymentWorkflow,
            targetProjectDeploymentWorkflow, connectionResolver, unresolvedConnectionIds);

        syncedProjectDeploymentWorkflow.setConnections(connections);

        if (syncedProjectDeploymentWorkflow.isEnabled()) {
            List<ComponentConnection> missingConnections = missingConnections(workflow, connections);

            if (!missingConnections.isEmpty()) {
                syncedProjectDeploymentWorkflow.setEnabled(false);

                warnings.add(
                    missingConnectionWarning(
                        workflow.getLabel(), missingConnections, targetProjectDeploymentWorkflow == null));
            }
        }

        return syncedProjectDeploymentWorkflow;
    }

    private List<ProjectDeploymentWorkflowConnection> promotedConnections(
        Workflow workflow, String workflowUuid, ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow,
        @Nullable ProjectDeploymentWorkflow targetProjectDeploymentWorkflow, ConnectionResolver connectionResolver,
        Set<Long> unresolvedConnectionIds) {

        List<ProjectDeploymentWorkflowConnection> sourceConnections = sourceProjectDeploymentWorkflow.getConnections();
        List<ProjectDeploymentWorkflowConnection> connections = new ArrayList<>();

        for (ProjectDeploymentWorkflowConnection sourceConnection : sourceConnections) {
            Long targetConnectionId = connectionResolver.resolve(
                sourceConnection.getConnectionId(), nodeBindingKey(workflowUuid, sourceConnection));

            if (targetConnectionId == null) {
                unresolvedConnectionIds.add(sourceConnection.getConnectionId());
            } else {
                connections.add(
                    new ProjectDeploymentWorkflowConnection(
                        targetConnectionId, sourceConnection.getWorkflowConnectionKey(),
                        sourceConnection.getWorkflowNodeName()));
            }
        }

        if (targetProjectDeploymentWorkflow != null) {
            connections.addAll(
                targetOnlyConnections(workflow, sourceConnections, targetProjectDeploymentWorkflow.getConnections()));
        }

        return connections;
    }

    private List<ProjectDeploymentWorkflowConnection> targetOnlyConnections(
        Workflow workflow, List<ProjectDeploymentWorkflowConnection> sourceConnections,
        List<ProjectDeploymentWorkflowConnection> targetConnections) {

        List<ProjectDeploymentWorkflowConnection> candidateConnections = targetConnections.stream()
            .filter(targetConnection -> sourceConnections.stream()
                .noneMatch(sourceConnection -> isSameConnectionSlot(sourceConnection, targetConnection)))
            .toList();

        if (candidateConnections.isEmpty()) {
            return List.of();
        }

        List<Long> connectionIds = candidateConnections.stream()
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .distinct()
            .toList();

        Map<Long, String> componentNamesByConnectionId = new HashMap<>();

        for (Connection connection : connectionService.getConnections(connectionIds)) {
            componentNamesByConnectionId.put(connection.getId(), connection.getComponentName());
        }

        List<ComponentConnection> componentConnections = componentConnectionFacade.getComponentConnections(workflow);

        return candidateConnections.stream()
            .filter(candidateConnection -> {
                String componentName = componentNamesByConnectionId.get(candidateConnection.getConnectionId());

                return componentConnections.stream()
                    .anyMatch(componentConnection -> isSameConnectionSlot(candidateConnection, componentConnection) &&
                        Objects.equals(componentConnection.componentName(), componentName));
            })
            .toList();
    }

    private static String componentNames(List<ComponentConnection> componentConnections) {
        return componentConnections.stream()
            .map(ComponentConnection::componentName)
            .distinct()
            .sorted()
            .collect(Collectors.joining(", "));
    }

    private static boolean requiresInputs(Workflow workflow) {
        List<Workflow.Input> inputs = workflow.getInputs();

        return inputs.stream()
            .anyMatch(Workflow.Input::required);
    }

    private List<ComponentConnection> missingConnections(
        Workflow workflow, List<ProjectDeploymentWorkflowConnection> connections) {

        List<ComponentConnection> requiredComponentConnections =
            componentConnectionFacade.getRequiredComponentConnections(workflow);

        return requiredComponentConnections.stream()
            .filter(componentConnection -> connections.stream()
                .noneMatch(connection -> isSameConnectionSlot(connection, componentConnection)))
            .toList();
    }

    private static boolean isSameConnectionSlot(
        ProjectDeploymentWorkflowConnection connection, ComponentConnection componentConnection) {

        return Objects.equals(connection.getWorkflowNodeName(), componentConnection.workflowNodeName()) &&
            Objects.equals(connection.getWorkflowConnectionKey(), componentConnection.key());
    }

    private static boolean isSameConnectionSlot(
        ProjectDeploymentWorkflowConnection connection, ProjectDeploymentWorkflowConnection otherConnection) {

        return Objects.equals(connection.getWorkflowNodeName(), otherConnection.getWorkflowNodeName()) &&
            Objects.equals(connection.getWorkflowConnectionKey(), otherConnection.getWorkflowConnectionKey());
    }

    private Map<NodeBindingKey, Long> existingNodeBindings(ProjectDeployment source, ProjectDeployment target) {
        return existingNodeBindings(connectionIdsByNode(source), connectionIdsByNode(target));
    }

    private Map<NodeBindingKey, Long> existingNodeBindings(
        Map<NodeBindingKey, Long> sourceConnectionIdsByNode, Map<NodeBindingKey, Long> targetConnectionIdsByNode) {

        if (sourceConnectionIdsByNode.isEmpty() || targetConnectionIdsByNode.isEmpty()) {
            return Map.of();
        }

        Set<Long> connectionIds = new TreeSet<>(sourceConnectionIdsByNode.values());

        connectionIds.addAll(targetConnectionIdsByNode.values());

        Map<Long, Connection> connectionsById = new HashMap<>();

        for (Connection connection : connectionService.getConnections(List.copyOf(connectionIds))) {
            connectionsById.put(connection.getId(), connection);
        }

        Map<NodeBindingKey, Long> existingNodeBindings = new HashMap<>();

        for (Map.Entry<NodeBindingKey, Long> entry : targetConnectionIdsByNode.entrySet()) {
            Long sourceConnectionId = sourceConnectionIdsByNode.get(entry.getKey());

            if (sourceConnectionId != null && fitsSourceConnection(
                connectionsById.get(sourceConnectionId), connectionsById.get(entry.getValue()))) {

                existingNodeBindings.put(entry.getKey(), entry.getValue());
            }
        }

        return existingNodeBindings;
    }

    private Map<NodeBindingKey, Long> connectionIdsByNode(ProjectDeployment projectDeployment) {
        Map<String, String> uuidsByWorkflowId =
            uuidsByWorkflowId(getProjectId(projectDeployment), projectDeployment.getProjectVersion());

        Map<NodeBindingKey, Long> connectionIdsByNode = new LinkedHashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : getProjectDeploymentWorkflows(projectDeployment)) {
            String workflowUuid = uuidsByWorkflowId.get(projectDeploymentWorkflow.getWorkflowId());

            for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
                connectionIdsByNode.put(nodeBindingKey(workflowUuid, connection), connection.getConnectionId());
            }
        }

        return connectionIdsByNode;
    }

    private static boolean fitsSourceConnection(
        @Nullable Connection sourceConnection, @Nullable Connection targetConnection) {

        if (targetConnection == null) {
            return false;
        }

        return sourceConnection == null ||
            Objects.equals(sourceConnection.getComponentName(), targetConnection.getComponentName());
    }

    private Map<Long, Long> workflowIdMapping(
        ProjectDeployment source, ProjectDeployment target,
        List<ProjectDeploymentWorkflow> sourceProjectDeploymentWorkflows) {

        int sourceProjectVersion = source.getProjectVersion();

        Map<String, String> sourceUuidsByWorkflowId = uuidsByWorkflowId(getProjectId(source), sourceProjectVersion);
        Map<String, String> syncedUuidsByWorkflowId = uuidsByWorkflowId(getProjectId(target), sourceProjectVersion);

        Map<String, Long> targetIdsByUuid = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : getProjectDeploymentWorkflows(target)) {
            targetIdsByUuid.put(
                syncedUuidsByWorkflowId.get(projectDeploymentWorkflow.getWorkflowId()),
                projectDeploymentWorkflow.getId());
        }

        Map<Long, Long> workflowIdMapping = new HashMap<>();

        for (ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow : sourceProjectDeploymentWorkflows) {
            Long targetId =
                targetIdsByUuid.get(sourceUuidsByWorkflowId.get(sourceProjectDeploymentWorkflow.getWorkflowId()));

            if (targetId != null) {
                workflowIdMapping.put(sourceProjectDeploymentWorkflow.getId(), targetId);
            }
        }

        return workflowIdMapping;
    }

    private WorkflowReferences collectReferences(List<String> workflowIds, List<String> extensionDataTableNames) {
        Set<String> dataTableNames = new LinkedHashSet<>();
        Set<Long> knowledgeBaseIds = new LinkedHashSet<>();
        Set<String> knowledgeBaseNames = new LinkedHashSet<>();

        for (String workflowId : workflowIds) {
            Workflow workflow = workflowService.getWorkflow(workflowId);

            visitNodes(workflow, DATA_TABLE_TYPE_PREFIX, parameters -> {
                String dataTableName = toLiteral(parameters.get(DATA_TABLE_NAME_PARAM));

                if (dataTableName != null) {
                    dataTableNames.add(dataTableName);
                }
            });

            visitNodes(workflow, KNOWLEDGE_BASE_TYPE_PREFIX, parameters -> {
                String knowledgeBaseName = toLiteral(parameters.get(KNOWLEDGE_BASE_NAME_PARAM));

                if (knowledgeBaseName != null) {
                    knowledgeBaseNames.add(knowledgeBaseName);
                }

                if (parameters.get(KNOWLEDGE_BASE_NAME_PARAM) instanceof String name && !name.isBlank()) {
                    return;
                }

                Long knowledgeBaseId = toKnowledgeBaseId(parameters.get(KNOWLEDGE_BASE_ID_PARAM));

                if (knowledgeBaseId != null) {
                    knowledgeBaseIds.add(knowledgeBaseId);
                }
            });
        }

        dataTableNames.addAll(extensionDataTableNames);

        return new WorkflowReferences(
            List.copyOf(dataTableNames), List.copyOf(knowledgeBaseNames), List.copyOf(knowledgeBaseIds));
    }

    private static @Nullable Long toKnowledgeBaseId(@Nullable Object knowledgeBaseId) {
        if (knowledgeBaseId instanceof Number number) {
            return number.longValue();
        }

        if (knowledgeBaseId instanceof String string && NumberUtils.isDigits(string)) {
            return Long.valueOf(string);
        }

        return null;
    }

    private static void visitNodes(Workflow workflow, String typePrefix, Consumer<Map<String, ?>> parametersConsumer) {
        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            visitNode(workflowTask.getType(), workflowTask.getParameters(), typePrefix, parametersConsumer);
            visitClusterElements(workflowTask.getExtensions(), typePrefix, parametersConsumer);
        }

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
            visitNode(workflowTrigger.getType(), workflowTrigger.getParameters(), typePrefix, parametersConsumer);
        }
    }

    private static void visitClusterElements(
        Map<String, ?> extensions, String typePrefix, Consumer<Map<String, ?>> parametersConsumer) {

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        for (Object value : clusterElementMap.values()) {
            List<?> items = value instanceof List<?> list ? list : List.of(value);

            for (Object item : items) {
                if (item instanceof ClusterElement clusterElement) {
                    visitNode(clusterElement.getType(), clusterElement.getParameters(), typePrefix, parametersConsumer);
                    visitClusterElements(clusterElement.getExtensions(), typePrefix, parametersConsumer);
                }
            }
        }
    }

    private static void visitNode(
        @Nullable String type, Map<String, ?> parameters, String typePrefix,
        Consumer<Map<String, ?>> parametersConsumer) {

        if (type != null && type.startsWith(typePrefix)) {
            parametersConsumer.accept(parameters);
        }
    }

    @Nullable
    private static String toLiteral(@Nullable Object value) {
        if (value instanceof String string && !string.isBlank() && !string.contains("${") && !string.startsWith("=")) {
            return string;
        }

        return null;
    }

    private List<ProjectDeploymentWorkflow> getProjectDeploymentWorkflows(ProjectDeployment projectDeployment) {
        return projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
            Objects.requireNonNull(projectDeployment.getId(), "id"));
    }

    private Map<String, ProjectDeploymentWorkflow> projectDeploymentWorkflowsByUuid(
        ProjectDeployment projectDeployment) {

        Map<String, String> uuidsByWorkflowId = uuidsByWorkflowId(
            getProjectId(projectDeployment), projectDeployment.getProjectVersion());
        Map<String, ProjectDeploymentWorkflow> projectDeploymentWorkflowsByUuid = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : getProjectDeploymentWorkflows(projectDeployment)) {
            projectDeploymentWorkflowsByUuid.put(
                uuidsByWorkflowId.get(projectDeploymentWorkflow.getWorkflowId()), projectDeploymentWorkflow);
        }

        return projectDeploymentWorkflowsByUuid;
    }

    private Map<String, String> uuidsByWorkflowId(long projectId, int projectVersion) {
        Map<String, String> uuidsByWorkflowId = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            uuidsByWorkflowId.put(projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString());
        }

        return uuidsByWorkflowId;
    }

    private Map<String, ProjectWorkflow> projectWorkflowsByWorkflowId(long projectId, int projectVersion) {
        Map<String, ProjectWorkflow> projectWorkflowsByWorkflowId = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            projectWorkflowsByWorkflowId.put(projectWorkflow.getWorkflowId(), projectWorkflow);
        }

        return projectWorkflowsByWorkflowId;
    }

    private List<String> getExtensionDataTableNames(
        long projectId, int projectVersion, @Nullable Long sourceProjectDeploymentId) {

        List<String> dataTableNames = new ArrayList<>();

        for (ProjectDeploymentPromotionExtension projectDeploymentPromotionExtension : getExtensions()) {
            dataTableNames.addAll(
                projectDeploymentPromotionExtension.getDataTableNames(
                    projectId, projectVersion, sourceProjectDeploymentId));
        }

        return dataTableNames;
    }

    private List<ProjectDeploymentPromotionExtension> getExtensions() {
        return projectDeploymentPromotionExtensionsProvider.orderedStream()
            .toList();
    }

    private static @Nullable Long getId(@Nullable ProjectDeployment projectDeployment) {
        return projectDeployment == null ? null : projectDeployment.getId();
    }

    private static long getProjectId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getProjectId(), "projectId");
    }

    private static NodeBindingKey nodeBindingKey(
        @Nullable String workflowUuid, ProjectDeploymentWorkflowConnection connection) {

        return new NodeBindingKey(
            workflowUuid, connection.getWorkflowNodeName(), connection.getWorkflowConnectionKey());
    }

    public record SourceBinding(
        @Nullable String workflowUuid, String workflowLabel, String nodeName, String key, long connectionId) {
    }

    public record SyncResult(
        Map<Long, Long> workflowIdMapping, List<Long> unresolvedConnectionIds, List<String> warnings) {

        public SyncResult {
            workflowIdMapping = Map.copyOf(workflowIdMapping);
            unresolvedConnectionIds = List.copyOf(unresolvedConnectionIds);
            warnings = List.copyOf(warnings);
        }
    }

    private record ConnectionResolver(
        Map<Long, Long> requestedMappings, Map<NodeBindingKey, Long> existingNodeBindings,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings) {

        @Nullable
        private Long resolve(long sourceConnectionId, NodeBindingKey nodeBindingKey) {
            Long targetConnectionId = requestedMappings.get(sourceConnectionId);

            if (targetConnectionId == null) {
                targetConnectionId = existingNodeBindings.get(nodeBindingKey);
            }

            if (targetConnectionId == null) {
                targetConnectionId = existingTargetConnectionMap.findTargetConnectionId(
                    sourceConnectionId, suggestedMappings.get(sourceConnectionId));
            }

            return targetConnectionId;
        }
    }

    private record NodeBindingKey(@Nullable String workflowUuid, String nodeName, String key) {
    }
}
