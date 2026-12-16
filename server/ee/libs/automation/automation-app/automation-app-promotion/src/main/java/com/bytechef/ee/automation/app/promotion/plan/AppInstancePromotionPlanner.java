/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppOperationType;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedApiCollection;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedWorkflow;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.VersionMismatch;
import com.bytechef.ee.automation.app.security.AppConnectionUsability;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.promotion.connection.PromotionConnectionCandidates;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Plans the promotion of an app instance's bindings into a target in another environment. Every change carries the
 * asset type and key of the spec's change model, so the acknowledgement hash covers exactly what is applied:
 * {@code APP_CONNECTION} keyed by binding key, {@code APP_CONNECTION_OPERATION} keyed {@code bindingKey#<action>} for
 * an action and {@code bindingKey#tool:<tool>} for a tool (a tool and an action may share a name),
 * {@code APP_CONNECTION_PROXY} keyed {@code bindingKey#proxy} and {@code bindingKey#proxy:<METHOD>},
 * {@code APP_WORKFLOW} keyed by workflow key, {@code APP_API_COLLECTION} keyed by collection lineage uuid,
 * {@code APP_WORKFLOW_VERSION} keyed by deployment uuid, and the synthetic {@code APP_VERSION} (version id) and
 * {@code APP_INSTANCE_TARGET} (target id, or {@code new}). Every change is destructive, so every change is
 * acknowledged. What a key does not show is hashed as a fingerprint beside the changes: the target connection of a
 * created or retargeted connection binding ({@code APP_CONNECTION|<bindingKey>|<connectionId>}), the target deployment
 * and workflow of a created or updated workflow binding
 * ({@code APP_WORKFLOW|<workflowKey>|<deploymentUuid>/<workflowUuid>}), the project versions of a version mismatch
 * ({@code APP_WORKFLOW_VERSION|<deploymentUuid>|<tested>/<target>}), and the target binding that a deferred change or a
 * widening of an existing binding edits ({@code <assetType>|<key>|<bindingId>@<bindingVersion>}), so a binding edited
 * after the preview makes the promote stale.
 *
 * <p>
 * A binding's target connection is the requested mapping, else the target binding's current connection, else the
 * suggested connection; a binding with none of them is not promoted and is reported.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionPlanner {

    public static final String APP_API_COLLECTION = "APP_API_COLLECTION";
    public static final String APP_CONNECTION = "APP_CONNECTION";
    public static final String APP_CONNECTION_OPERATION = "APP_CONNECTION_OPERATION";
    public static final String APP_CONNECTION_PROXY = "APP_CONNECTION_PROXY";
    public static final String APP_DATA_TABLE = "APP_DATA_TABLE";
    public static final String APP_INSTANCE_TARGET = "APP_INSTANCE_TARGET";
    public static final String APP_VERSION = "APP_VERSION";
    public static final String APP_WORKFLOW = "APP_WORKFLOW";
    public static final String APP_WORKFLOW_VERSION = "APP_WORKFLOW_VERSION";

    public static final String NEW_TARGET_KEY = "new";

    private static final String DATA_TABLE_ID = "dataTableId";
    private static final String DATA_TABLE_KEY = "dataTableKey";
    private static final String GRANTS_NEW_ACCESS = "Grants new access";
    private static final String POINTS_AT_ANOTHER_CONNECTION = "Points at another connection";
    private static final String PROXY = "proxy";
    private static final String REMOVES_ACCESS = "Removes access";

    private final ApiCollectionService apiCollectionService;
    private final AppApiCollectionService appApiCollectionService;
    private final AppBindingReferenceTranslator appBindingReferenceTranslator;
    private final AppConnectionService appConnectionService;
    private final AppConnectionUsability appConnectionUsability;
    private final AppDataTableService appDataTableService;
    private final AppWorkflowService appWorkflowService;
    private final ByteChefAppPromotionPreconditions byteChefAppPromotionPreconditions;
    private final ConnectionService connectionService;
    private final WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionPlanner(
        ApiCollectionService apiCollectionService, AppApiCollectionService appApiCollectionService,
        AppBindingReferenceTranslator appBindingReferenceTranslator, AppConnectionService appConnectionService,
        AppConnectionUsability appConnectionUsability, AppDataTableService appDataTableService,
        AppWorkflowService appWorkflowService, ByteChefAppPromotionPreconditions byteChefAppPromotionPreconditions,
        ConnectionService connectionService,
        WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper) {

        this.apiCollectionService = apiCollectionService;
        this.appApiCollectionService = appApiCollectionService;
        this.appBindingReferenceTranslator = appBindingReferenceTranslator;
        this.appConnectionService = appConnectionService;
        this.appConnectionUsability = appConnectionUsability;
        this.appDataTableService = appDataTableService;
        this.appWorkflowService = appWorkflowService;
        this.byteChefAppPromotionPreconditions = byteChefAppPromotionPreconditions;
        this.connectionService = connectionService;
        this.workspaceConnectionEnvironmentMapper = workspaceConnectionEnvironmentMapper;
    }

    /**
     * Plans the promotion of the source's bindings into the target, or into a new instance when {@code target} is
     * {@code null}. The target lives in the source instance's workspace.
     *
     * @throws com.bytechef.exception.ConfigurationException with {@code TARGET_CONNECTION_INVALID} when a requested
     *                                                       mapping names a source connection the source does not bind,
     *                                                       or a target connection the caller could not bind
     */
    public AppInstancePromotionPlan plan(
        AppInstance source, @Nullable AppInstance target, Environment targetEnvironment, AppVersion appVersion,
        Map<Long, Long> connectionMappings) {

        byteChefAppPromotionPreconditions.check(source, target, targetEnvironment, appVersion);

        long workspaceId = source.getWorkspaceId();

        List<PlannedChange> changes = new ArrayList<>();
        List<String> fingerprints = new ArrayList<>();
        List<AppConnection> targetConnectionBindings = target == null
            ? List.of() : appConnectionService.getBindings(target.getId());
        Set<Long> unresolvedConnectionIds = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();

        List<PromotionConnectionMapping> connections = planConnections(
            source, targetConnectionBindings, workspaceId, targetEnvironment, connectionMappings, changes,
            fingerprints, warnings, unresolvedConnectionIds);

        planWorkflows(source, target, workspaceId, targetEnvironment, changes, fingerprints, warnings);
        planApiCollections(source, target, workspaceId, targetEnvironment, changes, warnings);

        if (ByteChefAppPromotionPreconditions.isRunByByteChef(source)) {
            planDataTables(target, appVersion, changes);
        }

        fingerprints.addAll(bindingFingerprints(changes, targetConnectionBindings));

        changes.add(appVersionChange(appVersion));
        changes.add(targetChange(source, target));

        List<PromotionChange> promotionChanges = changes.stream()
            .map(PlannedChange::change)
            .toList();

        return new AppInstancePromotionPlan(
            changes, connections, warnings,
            PromotionChangeHashes.destructiveChangesHash(promotionChanges, fingerprints),
            List.copyOf(unresolvedConnectionIds));
    }

    private List<PromotionConnectionMapping> planConnections(
        AppInstance source, List<AppConnection> targetConnectionBindings, long workspaceId,
        Environment targetEnvironment, Map<Long, Long> connectionMappings, List<PlannedChange> changes,
        List<String> fingerprints, List<String> warnings, Set<Long> unresolvedConnectionIds) {

        List<AppConnection> sourceBindings = sortedByBindingKey(appConnectionService.getBindings(source.getId()));
        Map<String, AppConnection> targetBindings = byBindingKey(targetConnectionBindings);

        Set<Long> sourceConnectionIds = new LinkedHashSet<>();

        for (AppConnection sourceBinding : sourceBindings) {
            sourceConnectionIds.add(sourceBinding.getConnectionId());
        }

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(sourceConnectionIds, connectionMappings);

        Map<Long, Connection> sourceConnections = getConnectionsById(sourceConnectionIds);
        Map<Long, List<PromotionConnectionCandidate>> targetCandidates =
            getTargetCandidates(sourceConnections.values(), workspaceId, targetEnvironment);
        Map<Long, Long> suggestedConnectionIds =
            getSuggestedConnectionIds(workspaceId, sourceConnectionIds, targetEnvironment, targetCandidates);

        for (Map.Entry<Long, Long> connectionMapping : connectionMappings.entrySet()) {
            PromotionConnectionCandidates.checkIsCandidate(
                connectionMapping.getValue(), targetCandidates.getOrDefault(connectionMapping.getKey(), List.of()));
        }

        Map<Long, List<String>> usages = new LinkedHashMap<>();
        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);

        for (AppConnection sourceBinding : sourceBindings) {
            long sourceConnectionId = sourceBinding.getConnectionId();
            String bindingKey = sourceBinding.getBindingKey();

            List<String> connectionUsages = usages.computeIfAbsent(sourceConnectionId, id -> new ArrayList<>());

            connectionUsages.add(bindingKey);

            AppConnection targetBinding = targetBindings.get(bindingKey);

            if (targetBinding != null) {
                existingTargetConnectionMap.add(sourceConnectionId, targetBinding.getConnectionId());
            }

            Long targetConnectionId = resolveTargetConnectionId(
                sourceConnectionId, targetBinding, connectionMappings, suggestedConnectionIds);

            if (targetConnectionId == null) {
                Connection sourceConnection = sourceConnections.get(sourceConnectionId);

                warnings.add(
                    "Binding %s is not promoted: connection %s is not mapped to a connection in %s".formatted(
                        bindingKey,
                        sourceConnection == null ? String.valueOf(sourceConnectionId) : sourceConnection.getName(),
                        environmentName));
                unresolvedConnectionIds.add(sourceConnectionId);

                continue;
            }

            if (targetBinding == null) {
                planCreatedBinding(sourceBinding, targetConnectionId, changes, fingerprints);
            } else {
                planUpdatedBinding(sourceBinding, targetBinding, targetConnectionId, changes, fingerprints);
            }
        }

        Set<String> sourceBindingKeys = sourceBindings.stream()
            .map(AppConnection::getBindingKey)
            .collect(Collectors.toSet());

        for (AppConnection targetBinding : sortedByBindingKey(targetBindings.values())) {
            String bindingKey = targetBinding.getBindingKey();

            if (!sourceBindingKeys.contains(bindingKey)) {
                changes.add(
                    deferredChange(
                        Kind.DELETE, APP_CONNECTION, bindingKey, null, bindingKey, REMOVES_ACCESS,
                        ChangeClass.NARROWING, targetBinding.getId(), targetBinding.getVersion(),
                        Map.of("bindingKey", bindingKey)));
            }
        }

        return toConnectionMappings(
            sourceConnections, usages, existingTargetConnectionMap, suggestedConnectionIds, targetCandidates);
    }

    private void planCreatedBinding(
        AppConnection sourceBinding, long targetConnectionId, List<PlannedChange> changes, List<String> fingerprints) {

        String bindingKey = sourceBinding.getBindingKey();
        List<String> proxyMethods = getProxyMethods(sourceBinding);

        Map<String, Object> applyData = new HashMap<>();

        applyData.put("actionNames", sourceBinding.getOperationNames(AppOperationType.ACTION));
        applyData.put("bindingKey", bindingKey);
        applyData.put("proxyEnabled", sourceBinding.isProxyEnabled());
        applyData.put("proxyMethods", proxyMethods);
        applyData.put("targetConnectionId", targetConnectionId);
        applyData.put("toolNames", sourceBinding.getOperationNames(AppOperationType.TOOL));

        changes.add(widening(APP_CONNECTION, bindingKey, null, bindingKey, null, applyData));
        fingerprints.add(connectionFingerprint(bindingKey, targetConnectionId));

        for (AppOperationType operationType : AppOperationType.values()) {
            for (String operationName : sourceBinding.getOperationNames(operationType)) {
                changes.add(
                    operationChange(Kind.CREATE, bindingKey, operationType, operationName, targetConnectionId, null));
            }
        }

        if (sourceBinding.isProxyEnabled()) {
            planProxyChanges(Kind.CREATE, bindingKey, proxyMethods, targetConnectionId, null, changes);
        }
    }

    private void planUpdatedBinding(
        AppConnection sourceBinding, AppConnection targetBinding, long targetConnectionId,
        List<PlannedChange> changes, List<String> fingerprints) {

        String bindingKey = sourceBinding.getBindingKey();
        long previousConnectionId = targetBinding.getConnectionId();

        if (previousConnectionId != targetConnectionId) {
            changes.add(
                deferredChange(
                    Kind.UPDATE, APP_CONNECTION, bindingKey, null, bindingKey, POINTS_AT_ANOTHER_CONNECTION,
                    ChangeClass.RETARGET, targetBinding.getId(), targetBinding.getVersion(),
                    Map.of(
                        "bindingKey", bindingKey, "previousConnectionId", previousConnectionId, "targetConnectionId",
                        targetConnectionId)));
            fingerprints.add(connectionFingerprint(bindingKey, targetConnectionId));
        }

        for (AppOperationType operationType : AppOperationType.values()) {
            List<String> sourceOperationNames = sourceBinding.getOperationNames(operationType);
            List<String> targetOperationNames = targetBinding.getOperationNames(operationType);

            for (String operationName : sourceOperationNames) {
                if (!targetOperationNames.contains(operationName)) {
                    changes.add(
                        operationChange(
                            Kind.CREATE, bindingKey, operationType, operationName, targetConnectionId, targetBinding));
                }
            }

            for (String operationName : targetOperationNames) {
                if (!sourceOperationNames.contains(operationName)) {
                    changes.add(
                        operationChange(
                            Kind.DELETE, bindingKey, operationType, operationName, targetConnectionId, targetBinding));
                }
            }
        }

        List<String> sourceProxyMethods = getProxyMethods(sourceBinding);
        List<String> targetProxyMethods = getProxyMethods(targetBinding);

        if (sourceBinding.isProxyEnabled() && !targetBinding.isProxyEnabled()) {
            planProxyChanges(Kind.CREATE, bindingKey, sourceProxyMethods, targetConnectionId, targetBinding, changes);
        } else if (!sourceBinding.isProxyEnabled() && targetBinding.isProxyEnabled()) {
            planProxyChanges(Kind.DELETE, bindingKey, targetProxyMethods, targetConnectionId, targetBinding, changes);
        } else if (sourceBinding.isProxyEnabled()) {
            for (String proxyMethod : sourceProxyMethods) {
                if (!targetProxyMethods.contains(proxyMethod)) {
                    changes.add(
                        proxyChange(Kind.CREATE, bindingKey, proxyMethod, targetConnectionId, targetBinding));
                }
            }

            for (String proxyMethod : targetProxyMethods) {
                if (!sourceProxyMethods.contains(proxyMethod)) {
                    changes.add(
                        proxyChange(Kind.DELETE, bindingKey, proxyMethod, targetConnectionId, targetBinding));
                }
            }
        }
    }

    private static void planProxyChanges(
        Kind kind, String bindingKey, List<String> proxyMethods, long targetConnectionId,
        @Nullable AppConnection targetBinding, List<PlannedChange> changes) {

        changes.add(proxyChange(kind, bindingKey, null, targetConnectionId, targetBinding));

        for (String proxyMethod : proxyMethods) {
            changes.add(proxyChange(kind, bindingKey, proxyMethod, targetConnectionId, targetBinding));
        }
    }

    private void planWorkflows(
        AppInstance source, @Nullable AppInstance target, long workspaceId, Environment targetEnvironment,
        List<PlannedChange> changes, List<String> fingerprints, List<String> warnings) {

        List<AppWorkflow> sourceBindings = appWorkflowService.getBindings(source.getId());
        Map<String, AppWorkflow> targetBindings = new TreeMap<>();

        if (target != null) {
            for (AppWorkflow targetBinding : appWorkflowService.getBindings(target.getId())) {
                targetBindings.put(targetBinding.getWorkflowKey(), targetBinding);
            }
        }

        Map<UUID, PlannedChange> versionMismatchChanges = new LinkedHashMap<>();
        Set<String> sourceWorkflowKeys = new HashSet<>();

        for (AppWorkflow sourceBinding : sourceBindings) {
            String workflowKey = sourceBinding.getWorkflowKey();

            sourceWorkflowKeys.add(workflowKey);

            TranslatedWorkflow translatedWorkflow = appBindingReferenceTranslator.translateWorkflow(
                sourceBinding, workspaceId, targetEnvironment);

            if (translatedWorkflow.isSkipped()) {
                warnings.add(Objects.requireNonNull(translatedWorkflow.skipWarning()));

                continue;
            }

            long targetProjectDeploymentId = Objects.requireNonNull(translatedWorkflow.projectDeploymentId());
            UUID targetDeploymentUuid = Objects.requireNonNull(translatedWorkflow.deploymentUuid());
            String workflowUuid = Objects.requireNonNull(translatedWorkflow.workflowUuid());

            Map<String, Object> applyData = Map.of(
                "targetProjectDeploymentId", targetProjectDeploymentId, "workflowKey", workflowKey, "workflowUuid",
                workflowUuid);

            AppWorkflow targetBinding = targetBindings.get(workflowKey);

            String workflowFingerprint =
                APP_WORKFLOW + "|" + workflowKey + "|" + targetDeploymentUuid + "/" + workflowUuid;

            if (targetBinding == null) {
                changes.add(widening(APP_WORKFLOW, workflowKey, null, workflowKey, null, applyData));
                fingerprints.add(workflowFingerprint);
            } else if (targetBinding.getProjectDeploymentId() != targetProjectDeploymentId ||
                !Objects.equals(targetBinding.getWorkflowUuid(), workflowUuid)) {

                changes.add(
                    deferredChange(
                        Kind.UPDATE, APP_WORKFLOW, workflowKey, null, workflowKey, POINTS_AT_ANOTHER_CONNECTION,
                        ChangeClass.RETARGET, targetBinding.getId(), targetBinding.getVersion(), applyData));
                fingerprints.add(workflowFingerprint);
            }

            VersionMismatch versionMismatch = translatedWorkflow.versionMismatch();

            if (versionMismatch != null && !versionMismatchChanges.containsKey(versionMismatch.deploymentUuid())) {
                versionMismatchChanges.put(
                    versionMismatch.deploymentUuid(), versionMismatchChange(versionMismatch, targetEnvironment));
                fingerprints.add(
                    APP_WORKFLOW_VERSION + "|" + versionMismatch.deploymentUuid() + "|" +
                        versionMismatch.testedProjectVersion() + "/" + versionMismatch.targetProjectVersion());
            }
        }

        for (AppWorkflow targetBinding : targetBindings.values()) {
            String workflowKey = targetBinding.getWorkflowKey();

            if (!sourceWorkflowKeys.contains(workflowKey)) {
                changes.add(
                    deferredChange(
                        Kind.DELETE, APP_WORKFLOW, workflowKey, null, workflowKey, REMOVES_ACCESS,
                        ChangeClass.NARROWING, targetBinding.getId(), targetBinding.getVersion(),
                        Map.of("workflowKey", workflowKey)));
            }
        }

        changes.addAll(versionMismatchChanges.values());
    }

    private void planApiCollections(
        AppInstance source, @Nullable AppInstance target, long workspaceId, Environment targetEnvironment,
        List<PlannedChange> changes, List<String> warnings) {

        Map<UUID, AppApiCollection> targetBindings = new LinkedHashMap<>();
        Map<UUID, String> targetNames = new HashMap<>();

        if (target != null) {
            for (AppApiCollection targetBinding : appApiCollectionService.getBindings(target.getId())) {
                Optional<ApiCollection> apiCollection =
                    apiCollectionService.fetchApiCollection(targetBinding.getApiCollectionId());

                if (apiCollection.isPresent()) {
                    ApiCollection targetApiCollection = apiCollection.get();

                    targetBindings.putIfAbsent(targetApiCollection.getUuid(), targetBinding);
                    targetNames.putIfAbsent(targetApiCollection.getUuid(), targetApiCollection.getName());
                }
            }
        }

        Set<UUID> sourceLineageUuids = new HashSet<>();

        for (AppApiCollection sourceBinding : appApiCollectionService.getBindings(source.getId())) {
            TranslatedApiCollection translatedApiCollection = appBindingReferenceTranslator.translateApiCollection(
                sourceBinding, workspaceId, targetEnvironment);

            UUID lineageUuid = translatedApiCollection.lineageUuid();

            if (lineageUuid != null) {
                sourceLineageUuids.add(lineageUuid);
            }

            if (translatedApiCollection.isSkipped()) {
                warnings.add(Objects.requireNonNull(translatedApiCollection.skipWarning()));

                continue;
            }

            UUID translatedLineageUuid = Objects.requireNonNull(lineageUuid);

            if (!targetBindings.containsKey(translatedLineageUuid)) {
                changes.add(
                    widening(
                        APP_API_COLLECTION, translatedLineageUuid.toString(), null,
                        Objects.requireNonNull(translatedApiCollection.name()), null,
                        Map.of(
                            "targetApiCollectionId",
                            Objects.requireNonNull(translatedApiCollection.apiCollectionId()))));
            }
        }

        for (Map.Entry<UUID, AppApiCollection> targetBindingEntry : targetBindings.entrySet()) {
            UUID lineageUuid = targetBindingEntry.getKey();

            if (!sourceLineageUuids.contains(lineageUuid)) {
                AppApiCollection targetBinding = targetBindingEntry.getValue();

                changes.add(
                    deferredChange(
                        Kind.DELETE, APP_API_COLLECTION, lineageUuid.toString(), null, targetNames.get(lineageUuid),
                        REMOVES_ACCESS, ChangeClass.NARROWING, targetBinding.getId(), targetBinding.getVersion(),
                        Map.of("targetApiCollectionId", targetBinding.getApiCollectionId())));
            }
        }
    }

    private void planDataTables(@Nullable AppInstance target, AppVersion appVersion, List<PlannedChange> changes) {
        Map<String, Object> bindingSet = ByteChefAppPromotionPreconditions.getBindingSet(appVersion);
        List<AppDataTable> targetBindings = target == null
            ? List.of() : appDataTableService.getBindings(target.getId());

        List<String> differences = ByteChefAppBindingSets.dataTableDifferences(
            bindingSet, ByteChefAppBindingSets.ofDataTables(targetBindings));

        Map<String, AppDataTable> targetBindingsByKey = new TreeMap<>();

        for (AppDataTable targetBinding : targetBindings) {
            targetBindingsByKey.put(targetBinding.getKey(), targetBinding);
        }

        for (AppDataTableBindingDTO binding : ByteChefAppBindingSets.getDataTableBindings(bindingSet)) {
            String key = binding.key();

            Map<String, Object> applyData = Map.of(DATA_TABLE_ID, binding.dataTableId(), DATA_TABLE_KEY, key);

            AppDataTable targetBinding = targetBindingsByKey.remove(key);

            if (targetBinding == null) {
                changes.add(widening(APP_DATA_TABLE, key, null, key, null, applyData));

                continue;
            }

            String attributePrefix = key + ".";

            String changedAttributes = differences.stream()
                .filter(difference -> difference.startsWith(attributePrefix))
                .map(difference -> difference.substring(attributePrefix.length()))
                .collect(Collectors.joining(", "));

            if (!changedAttributes.isEmpty()) {
                changes.add(
                    deferredChange(
                        Kind.UPDATE, APP_DATA_TABLE, key, null, key, "Changes " + changedAttributes,
                        ChangeClass.RETARGET, targetBinding.getId(), targetBinding.getVersion(), applyData));
            }
        }

        for (AppDataTable targetBinding : targetBindingsByKey.values()) {
            String key = targetBinding.getKey();

            changes.add(
                deferredChange(
                    Kind.DELETE, APP_DATA_TABLE, key, null, key, REMOVES_ACCESS, ChangeClass.NARROWING,
                    targetBinding.getId(), targetBinding.getVersion(),
                    Map.of(DATA_TABLE_ID, targetBinding.getDataTableId(), DATA_TABLE_KEY, key)));
        }
    }

    private Map<Long, Connection> getConnectionsById(Collection<Long> connectionIds) {
        if (connectionIds.isEmpty()) {
            return Map.of();
        }

        List<Long> sortedConnectionIds = connectionIds.stream()
            .distinct()
            .sorted()
            .toList();

        Map<Long, Connection> connectionsById = new LinkedHashMap<>();

        for (Connection connection : connectionService.getConnections(sortedConnectionIds)) {
            connectionsById.put(connection.getId(), connection);
        }

        return connectionsById;
    }

    private Map<Long, Long> getSuggestedConnectionIds(
        long workspaceId, Set<Long> sourceConnectionIds, Environment targetEnvironment,
        Map<Long, List<PromotionConnectionCandidate>> targetCandidates) {

        Map<Long, Long> suggestedConnectionIds = new HashMap<>();

        Map<Long, Long> suggestions =
            workspaceConnectionEnvironmentMapper.suggest(workspaceId, sourceConnectionIds, targetEnvironment);

        for (Map.Entry<Long, Long> suggestion : suggestions.entrySet()) {
            List<PromotionConnectionCandidate> candidates =
                targetCandidates.getOrDefault(suggestion.getKey(), List.of());

            boolean usable = candidates.stream()
                .anyMatch(candidate -> candidate.connectionId() == suggestion.getValue());

            if (usable) {
                suggestedConnectionIds.put(suggestion.getKey(), suggestion.getValue());
            }
        }

        return suggestedConnectionIds;
    }

    private Map<Long, List<PromotionConnectionCandidate>> getTargetCandidates(
        Collection<Connection> sourceConnections, long workspaceId, Environment targetEnvironment) {

        Map<Long, List<PromotionConnectionCandidate>> targetCandidates = new HashMap<>();

        for (Connection sourceConnection : sourceConnections) {
            List<PromotionConnectionCandidate> candidates = workspaceConnectionEnvironmentMapper.candidates(
                workspaceId, sourceConnection.getComponentName(), sourceConnection.getConnectionVersion(),
                targetEnvironment);

            Map<Long, Connection> candidateConnections = getConnectionsById(
                candidates.stream()
                    .map(PromotionConnectionCandidate::connectionId)
                    .toList());

            List<PromotionConnectionCandidate> usableCandidates = candidates.stream()
                .filter(candidate -> {
                    Connection candidateConnection = candidateConnections.get(candidate.connectionId());

                    return candidateConnection != null && appConnectionUsability.isBindableAndUsable(
                        workspaceId, targetEnvironment, candidateConnection);
                })
                .toList();

            targetCandidates.put(sourceConnection.getId(), usableCandidates);
        }

        return targetCandidates;
    }

    private static PlannedChange appVersionChange(AppVersion appVersion) {
        long appVersionId = appVersion.getId();

        return new PlannedChange(
            new PromotionChange(
                Kind.UPDATE, APP_VERSION, String.valueOf(appVersionId), null, appVersion.getName(), null, true),
            ChangeClass.SYNTHETIC, null, null, Map.of("appVersionId", appVersionId));
    }

    private static List<String> getProxyMethods(AppConnection appConnection) {
        if (!appConnection.isProxyEnabled()) {
            return List.of();
        }

        List<String> proxyMethods = appConnection.getProxyAllowedMethodList();

        return proxyMethods.stream()
            .sorted()
            .toList();
    }

    private static List<String> bindingFingerprints(
        List<PlannedChange> changes, List<AppConnection> targetConnectionBindings) {

        Map<Long, Long> targetConnectionBindingVersions = new HashMap<>();

        for (AppConnection targetConnectionBinding : targetConnectionBindings) {
            targetConnectionBindingVersions.put(
                targetConnectionBinding.getId(), (long) targetConnectionBinding.getVersion());
        }

        List<String> bindingFingerprints = new ArrayList<>();

        for (PlannedChange plannedChange : changes) {
            Long bindingId = plannedChange.bindingId();

            if (bindingId == null) {
                continue;
            }

            Long bindingVersion = plannedChange.isDeferred()
                ? plannedChange.bindingVersion() : targetConnectionBindingVersions.get(bindingId);

            if (bindingVersion == null) {
                continue;
            }

            PromotionChange promotionChange = plannedChange.change();

            bindingFingerprints.add(
                promotionChange.assetType() + "|" + promotionChange.key() + "|" + bindingId + "@" + bindingVersion);
        }

        return bindingFingerprints;
    }

    private static Map<String, AppConnection> byBindingKey(List<AppConnection> appConnections) {
        Map<String, AppConnection> appConnectionsByBindingKey = new LinkedHashMap<>();

        for (AppConnection appConnection : appConnections) {
            appConnectionsByBindingKey.put(appConnection.getBindingKey(), appConnection);
        }

        return appConnectionsByBindingKey;
    }

    private static PlannedChange deferredChange(
        Kind kind, String assetType, String key, @Nullable String parentName, @Nullable String name, String detail,
        ChangeClass changeClass, @Nullable Long bindingId, int bindingVersion, Map<String, ?> applyData) {

        return new PlannedChange(
            new PromotionChange(kind, assetType, key, parentName, name == null ? key : name, detail, true),
            changeClass, bindingId, (long) bindingVersion, applyData);
    }

    private static PlannedChange operationChange(
        Kind kind, String bindingKey, AppOperationType operationType, String operationName, long targetConnectionId,
        @Nullable AppConnection targetBinding) {

        String key = operationType == AppOperationType.TOOL
            ? bindingKey + "#tool:" + operationName : bindingKey + "#" + operationName;

        Map<String, Object> applyData = Map.of(
            "bindingKey", bindingKey, "operationName", operationName, "operationType", operationType.name(),
            "targetConnectionId", targetConnectionId);

        return bindingPartChange(
            kind, APP_CONNECTION_OPERATION, key, bindingKey, operationName, targetBinding, applyData);
    }

    private static PlannedChange proxyChange(
        Kind kind, String bindingKey, @Nullable String proxyMethod, long targetConnectionId,
        @Nullable AppConnection targetBinding) {

        Map<String, Object> applyData = new HashMap<>();

        applyData.put("bindingKey", bindingKey);
        applyData.put("targetConnectionId", targetConnectionId);

        String key = bindingKey + "#" + PROXY;
        String name = PROXY;

        if (proxyMethod != null) {
            applyData.put("proxyMethod", proxyMethod);

            key = key + ":" + proxyMethod;
            name = proxyMethod;
        }

        return bindingPartChange(kind, APP_CONNECTION_PROXY, key, bindingKey, name, targetBinding, applyData);
    }

    private static PlannedChange bindingPartChange(
        Kind kind, String assetType, String key, String bindingKey, String name, @Nullable AppConnection targetBinding,
        Map<String, ?> applyData) {

        if (kind == Kind.DELETE) {
            AppConnection deletedFromBinding = Objects.requireNonNull(targetBinding);

            return deferredChange(
                kind, assetType, key, bindingKey, name, REMOVES_ACCESS, ChangeClass.NARROWING,
                deletedFromBinding.getId(), deletedFromBinding.getVersion(), applyData);
        }

        return widening(assetType, key, bindingKey, name, targetBinding == null ? null : targetBinding.getId(),
            applyData);
    }

    private static @Nullable Long resolveTargetConnectionId(
        long sourceConnectionId, @Nullable AppConnection targetBinding, Map<Long, Long> connectionMappings,
        Map<Long, Long> suggestedConnectionIds) {

        Long requestedConnectionId = connectionMappings.get(sourceConnectionId);

        if (requestedConnectionId != null) {
            return requestedConnectionId;
        }

        if (targetBinding != null) {
            return targetBinding.getConnectionId();
        }

        return suggestedConnectionIds.get(sourceConnectionId);
    }

    private static List<AppConnection> sortedByBindingKey(Collection<AppConnection> appConnections) {
        return appConnections.stream()
            .sorted(Comparator.comparing(AppConnection::getBindingKey))
            .toList();
    }

    private static PlannedChange targetChange(AppInstance source, @Nullable AppInstance target) {
        if (target == null) {
            return new PlannedChange(
                new PromotionChange(
                    Kind.UPDATE, APP_INSTANCE_TARGET, NEW_TARGET_KEY, null, source.getName(), null, true),
                ChangeClass.SYNTHETIC, null, null, Map.of());
        }

        long targetId = target.getId();

        return new PlannedChange(
            new PromotionChange(
                Kind.UPDATE, APP_INSTANCE_TARGET, String.valueOf(targetId), null, target.getName(), null, true),
            ChangeClass.SYNTHETIC, null, null, Map.of("targetAppInstanceId", targetId));
    }

    private List<PromotionConnectionMapping> toConnectionMappings(
        Map<Long, Connection> sourceConnections, Map<Long, List<String>> usages,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedConnectionIds,
        Map<Long, List<PromotionConnectionCandidate>> targetCandidates) {

        List<PromotionConnectionMapping> connectionMappings = new ArrayList<>();

        for (Connection sourceConnection : sourceConnections.values()) {
            long sourceConnectionId = sourceConnection.getId();

            Long suggestedTargetConnectionId = existingTargetConnectionMap.findTargetConnectionId(
                sourceConnectionId, suggestedConnectionIds.get(sourceConnectionId));

            connectionMappings.add(
                new PromotionConnectionMapping(
                    sourceConnectionId, sourceConnection.getName(), sourceConnection.getComponentName(),
                    sourceConnection.getConnectionVersion(), suggestedTargetConnectionId,
                    existingTargetConnectionMap.getTargetConnectionIds(sourceConnectionId),
                    usages.getOrDefault(sourceConnectionId, List.of()),
                    targetCandidates.getOrDefault(sourceConnectionId, List.of())));
        }

        return connectionMappings;
    }

    private static String connectionFingerprint(String bindingKey, long targetConnectionId) {
        return APP_CONNECTION + "|" + bindingKey + "|" + targetConnectionId;
    }

    private static PlannedChange versionMismatchChange(
        VersionMismatch versionMismatch, Environment targetEnvironment) {

        UUID deploymentUuid = versionMismatch.deploymentUuid();

        String detail = "Tested against project version %d; %s runs version %d".formatted(
            versionMismatch.testedProjectVersion(), PromotionEnvironmentUtils.displayName(targetEnvironment),
            versionMismatch.targetProjectVersion());

        return new PlannedChange(
            new PromotionChange(
                Kind.UPDATE, APP_WORKFLOW_VERSION, deploymentUuid.toString(), null, versionMismatch.deploymentName(),
                detail, true),
            ChangeClass.VERSION_MISMATCH, null, null,
            Map.of(
                "deploymentUuid", deploymentUuid.toString(), "targetProjectVersion",
                versionMismatch.targetProjectVersion(), "testedProjectVersion",
                versionMismatch.testedProjectVersion()));
    }

    private static PlannedChange widening(
        String assetType, String key, @Nullable String parentName, String name, @Nullable Long bindingId,
        Map<String, ?> applyData) {

        return new PlannedChange(
            new PromotionChange(Kind.CREATE, assetType, key, parentName, name, GRANTS_NEW_ACCESS, true),
            ChangeClass.WIDENING, bindingId, null, applyData);
    }
}
