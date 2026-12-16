/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppOperationType;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService.BindResult;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionBindingWriter {

    private static final String ACTION_NAMES = "actionNames";
    private static final String BINDING_KEY = "bindingKey";
    private static final String OPERATION_NAME = "operationName";
    private static final String OPERATION_TYPE = "operationType";
    private static final String PROXY_ENABLED = "proxyEnabled";
    private static final String PROXY_METHOD = "proxyMethod";
    private static final String PROXY_METHODS = "proxyMethods";
    private static final String TARGET_API_COLLECTION_ID = "targetApiCollectionId";
    private static final String TARGET_CONNECTION_ID = "targetConnectionId";
    private static final String TARGET_PROJECT_DEPLOYMENT_ID = "targetProjectDeploymentId";
    private static final String TOOL_NAMES = "toolNames";
    private static final String WORKFLOW_KEY = "workflowKey";
    private static final String WORKFLOW_UUID = "workflowUuid";

    private final AppApiCollectionService appApiCollectionService;
    private final AppConnectionService appConnectionService;
    private final AppDataTableService appDataTableService;
    private final AppWorkflowService appWorkflowService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionBindingWriter(
        AppApiCollectionService appApiCollectionService, AppConnectionService appConnectionService,
        AppDataTableService appDataTableService, AppWorkflowService appWorkflowService) {

        this.appApiCollectionService = appApiCollectionService;
        this.appConnectionService = appConnectionService;
        this.appDataTableService = appDataTableService;
        this.appWorkflowService = appWorkflowService;
    }

    public List<RecordedChange> applyByteChefChanges(
        AppInstance target, List<RecordedChange> changes, List<AppDataTableBindingDTO> dataTableBindings) {

        Map<String, AppDataTableBindingDTO> dataTableBindingsByKey = new HashMap<>();

        for (AppDataTableBindingDTO dataTableBinding : dataTableBindings) {
            dataTableBindingsByKey.put(dataTableBinding.key(), dataTableBinding);
        }

        List<RecordedChange> appliedChanges = new ArrayList<>();

        for (RecordedChange change : changes) {
            if (change.kind() == Kind.DELETE) {
                unbindByteChefBinding(target.getId(), change);

                appliedChanges.add(change);
            }
        }

        for (RecordedChange change : changes) {
            if (change.kind() != Kind.DELETE) {
                appliedChanges.add(bindByteChefBinding(target, change, dataTableBindingsByKey));
            }
        }

        return appliedChanges;
    }

    public List<RecordedChange> applyWidenings(AppInstance target, List<RecordedChange> widenings) {
        List<RecordedChange> appliedWidenings = new ArrayList<>();

        Map<String, List<RecordedChange>> connectionWideningsByBindingKey = groupConnectionChanges(widenings);

        for (Map.Entry<String, List<RecordedChange>> connectionWidenings : connectionWideningsByBindingKey.entrySet()) {
            AppConnection binding = widenConnectionBinding(
                target, connectionWidenings.getKey(), connectionWidenings.getValue());

            for (RecordedChange connectionWidening : connectionWidenings.getValue()) {
                appliedWidenings.add(connectionWidening.withBinding(binding.getId(), binding.getVersion()));
            }
        }

        for (RecordedChange widening : widenings) {
            String assetType = widening.assetType();

            if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
                Map<String, ?> applyData = widening.applyData();

                AppWorkflow binding = appWorkflowService.bind(
                    target, getString(applyData, WORKFLOW_KEY), getLong(applyData, TARGET_PROJECT_DEPLOYMENT_ID),
                    getString(applyData, WORKFLOW_UUID));

                appliedWidenings.add(widening.withBinding(binding.getId(), binding.getVersion()));
            } else if (assetType.equals(AppInstancePromotionPlanner.APP_API_COLLECTION)) {
                BindResult bindResult = appApiCollectionService.bind(
                    target.getId(), getLong(widening.applyData(), TARGET_API_COLLECTION_ID));

                AppApiCollection binding = bindResult.appApiCollection();

                appliedWidenings.add(widening.withBinding(binding.getId(), binding.getVersion()));
            }
        }

        return appliedWidenings;
    }

    public void applyDeferredChanges(AppInstance target, List<RecordedChange> deferredChanges) {
        long targetId = target.getId();

        Map<String, List<RecordedChange>> connectionChangesByBindingKey = groupConnectionChanges(deferredChanges);

        for (Map.Entry<String, List<RecordedChange>> connectionChanges : connectionChangesByBindingKey.entrySet()) {
            String bindingKey = connectionChanges.getKey();
            List<RecordedChange> changes = connectionChanges.getValue();

            if (changes.stream()
                .anyMatch(change -> isConnectionBinding(change) && change.kind() == Kind.DELETE)) {

                appConnectionService.unbind(targetId, bindingKey);

                continue;
            }

            Optional<AppConnection> bindingOptional = appConnectionService.fetchBinding(targetId, bindingKey);

            if (bindingOptional.isEmpty()) {
                continue;
            }

            ConnectionBindingState connectionBindingState = ConnectionBindingState.of(bindingOptional.get());

            for (RecordedChange change : changes) {
                if (isConnectionBinding(change)) {
                    connectionBindingState.retarget(getLong(change.applyData(), TARGET_CONNECTION_ID));
                } else {
                    connectionBindingState.remove(change);
                }
            }

            connectionBindingState.bind(appConnectionService, target, bindingKey);
        }

        for (RecordedChange deferredChange : deferredChanges) {
            String assetType = deferredChange.assetType();
            Map<String, ?> applyData = deferredChange.applyData();

            if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
                String workflowKey = getString(applyData, WORKFLOW_KEY);

                if (deferredChange.kind() == Kind.DELETE) {
                    appWorkflowService.unbind(targetId, workflowKey);
                } else {
                    appWorkflowService.bind(
                        target, workflowKey, getLong(applyData, TARGET_PROJECT_DEPLOYMENT_ID),
                        getString(applyData, WORKFLOW_UUID));
                }
            } else if (assetType.equals(AppInstancePromotionPlanner.APP_API_COLLECTION)) {
                appApiCollectionService.unbind(targetId, getLong(applyData, TARGET_API_COLLECTION_ID));
            }
        }
    }

    public boolean isBindingUnchanged(long targetId, RecordedChange change) {
        Long bindingVersion = change.bindingVersion();

        if (bindingVersion == null) {
            return true;
        }

        Optional<CurrentBinding> currentBindingOptional = fetchCurrentBinding(targetId, change);

        if (currentBindingOptional.isEmpty()) {
            return false;
        }

        CurrentBinding currentBinding = currentBindingOptional.get();
        Long bindingId = change.bindingId();

        return (bindingId == null || bindingId == currentBinding.id()) && bindingVersion == currentBinding.version();
    }

    public void revertWidenings(AppInstance target, List<RecordedChange> widenings) {
        long targetId = target.getId();

        Map<String, List<RecordedChange>> connectionWideningsByBindingKey = groupConnectionChanges(widenings);

        for (Map.Entry<String, List<RecordedChange>> connectionWidenings : connectionWideningsByBindingKey.entrySet()) {
            String bindingKey = connectionWidenings.getKey();
            List<RecordedChange> changes = connectionWidenings.getValue();

            if (changes.stream()
                .anyMatch(AppInstancePromotionBindingWriter::isConnectionBinding)) {

                appConnectionService.unbind(targetId, bindingKey);

                continue;
            }

            Optional<AppConnection> bindingOptional = appConnectionService.fetchBinding(targetId, bindingKey);

            if (bindingOptional.isEmpty()) {
                continue;
            }

            ConnectionBindingState connectionBindingState = ConnectionBindingState.of(bindingOptional.get());

            for (RecordedChange change : changes) {
                connectionBindingState.remove(change);
            }

            connectionBindingState.bind(appConnectionService, target, bindingKey);
        }

        for (RecordedChange widening : widenings) {
            String assetType = widening.assetType();
            Map<String, ?> applyData = widening.applyData();

            if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
                appWorkflowService.unbind(targetId, getString(applyData, WORKFLOW_KEY));
            } else if (assetType.equals(AppInstancePromotionPlanner.APP_API_COLLECTION)) {
                appApiCollectionService.unbind(targetId, getLong(applyData, TARGET_API_COLLECTION_ID));
            }
        }
    }

    private RecordedChange bindByteChefBinding(
        AppInstance target, RecordedChange change, Map<String, AppDataTableBindingDTO> dataTableBindingsByKey) {

        String assetType = change.assetType();
        String key = change.key();

        if (assetType.equals(AppInstancePromotionPlanner.APP_DATA_TABLE)) {
            AppDataTable binding = appDataTableService.bind(
                target.getId(), Objects.requireNonNull(dataTableBindingsByKey.get(key), key));

            return change.withBinding(binding.getId(), binding.getVersion());
        }

        if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
            Map<String, ?> applyData = change.applyData();

            AppWorkflow binding = appWorkflowService.bind(
                target, key, getLong(applyData, TARGET_PROJECT_DEPLOYMENT_ID), getString(applyData, WORKFLOW_UUID));

            return change.withBinding(binding.getId(), binding.getVersion());
        }

        throw newUnexpectedChangeException(target.getId(), change);
    }

    private void unbindByteChefBinding(long targetId, RecordedChange change) {
        String assetType = change.assetType();

        if (assetType.equals(AppInstancePromotionPlanner.APP_DATA_TABLE)) {
            appDataTableService.unbind(targetId, change.key());
        } else if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
            appWorkflowService.unbind(targetId, change.key());
        } else {
            throw newUnexpectedChangeException(targetId, change);
        }
    }

    private static IllegalStateException newUnexpectedChangeException(long targetId, RecordedChange change) {
        return new IllegalStateException(
            "App instance %s is run by ByteChef and cannot take a change of %s".formatted(
                targetId, change.assetType()));
    }

    private AppConnection widenConnectionBinding(AppInstance target, String bindingKey, List<RecordedChange> changes) {
        Optional<RecordedChange> createdBinding = changes.stream()
            .filter(AppInstancePromotionBindingWriter::isConnectionBinding)
            .findFirst();

        if (createdBinding.isPresent()) {
            RecordedChange createdBindingChange = createdBinding.get();

            Map<String, ?> applyData = createdBindingChange.applyData();

            return appConnectionService.bind(
                target, bindingKey, getLong(applyData, TARGET_CONNECTION_ID), getStrings(applyData, ACTION_NAMES),
                getStrings(applyData, TOOL_NAMES), Boolean.TRUE.equals(applyData.get(PROXY_ENABLED)),
                getStrings(applyData, PROXY_METHODS));
        }

        Optional<AppConnection> bindingOptional = appConnectionService.fetchBinding(target.getId(), bindingKey);

        AppConnection binding = bindingOptional.orElseThrow(
            () -> new IllegalStateException(
                "App instance %s has no binding %s to widen".formatted(target.getId(), bindingKey)));

        ConnectionBindingState connectionBindingState = ConnectionBindingState.of(binding);

        for (RecordedChange change : changes) {
            connectionBindingState.add(change);
        }

        return connectionBindingState.bind(appConnectionService, target, bindingKey);
    }

    private Optional<CurrentBinding> fetchCurrentBinding(long targetId, RecordedChange change) {
        Map<String, ?> applyData = change.applyData();

        if (isConnectionChange(change)) {
            Optional<AppConnection> bindingOptional = appConnectionService.fetchBinding(
                targetId, getString(applyData, BINDING_KEY));

            return bindingOptional.map(binding -> new CurrentBinding(binding.getId(), binding.getVersion()));
        }

        String assetType = change.assetType();

        if (assetType.equals(AppInstancePromotionPlanner.APP_WORKFLOW)) {
            Optional<AppWorkflow> bindingOptional = appWorkflowService.fetchBinding(
                targetId, getString(applyData, WORKFLOW_KEY));

            return bindingOptional.map(binding -> new CurrentBinding(binding.getId(), binding.getVersion()));
        }

        if (assetType.equals(AppInstancePromotionPlanner.APP_API_COLLECTION)) {
            long apiCollectionId = getLong(applyData, TARGET_API_COLLECTION_ID);

            return appApiCollectionService.getBindings(targetId)
                .stream()
                .filter(binding -> Objects.equals(binding.getApiCollectionId(), apiCollectionId))
                .findFirst()
                .map(binding -> new CurrentBinding(binding.getId(), binding.getVersion()));
        }

        return Optional.empty();
    }

    private static Map<String, List<RecordedChange>> groupConnectionChanges(List<RecordedChange> changes) {
        Map<String, List<RecordedChange>> connectionChanges = new LinkedHashMap<>();

        for (RecordedChange change : changes) {
            if (isConnectionChange(change)) {
                List<RecordedChange> bindingChanges = connectionChanges.computeIfAbsent(
                    getString(change.applyData(), BINDING_KEY), bindingKey -> new ArrayList<>());

                bindingChanges.add(change);
            }
        }

        return connectionChanges;
    }

    private static boolean isConnectionChange(RecordedChange change) {
        String assetType = change.assetType();

        return assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION) ||
            assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_OPERATION) ||
            assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_PROXY);
    }

    private static boolean isConnectionBinding(RecordedChange change) {
        String assetType = change.assetType();

        return assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION);
    }

    private static long getLong(Map<String, ?> applyData, String name) {
        Object value = Objects.requireNonNull(applyData.get(name), name);

        if (value instanceof Number number) {
            return number.longValue();
        }

        return Long.parseLong(String.valueOf(value));
    }

    private static String getString(Map<String, ?> applyData, String name) {
        return String.valueOf(Objects.requireNonNull(applyData.get(name), name));
    }

    private static @Nullable String getNullableString(Map<String, ?> applyData, String name) {
        Object value = applyData.get(name);

        return value == null ? null : String.valueOf(value);
    }

    private static List<String> getStrings(Map<String, ?> applyData, String name) {
        if (!(applyData.get(name) instanceof List<?> values)) {
            return List.of();
        }

        return values.stream()
            .map(String::valueOf)
            .toList();
    }

    private record CurrentBinding(long id, long version) {
    }

    private static final class ConnectionBindingState {

        private final Set<String> actionNames;
        private long connectionId;
        private boolean proxyEnabled;
        private final Set<String> proxyMethods;
        private final Set<String> toolNames;

        private ConnectionBindingState(AppConnection binding) {
            actionNames = new LinkedHashSet<>(binding.getOperationNames(AppOperationType.ACTION));
            connectionId = binding.getConnectionId();
            proxyEnabled = binding.isProxyEnabled();
            proxyMethods = new LinkedHashSet<>(proxyEnabled ? binding.getProxyAllowedMethodList() : List.of());
            toolNames = new LinkedHashSet<>(binding.getOperationNames(AppOperationType.TOOL));
        }

        static ConnectionBindingState of(AppConnection binding) {
            return new ConnectionBindingState(binding);
        }

        void add(RecordedChange change) {
            Map<String, ?> applyData = change.applyData();
            String assetType = change.assetType();

            if (assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_OPERATION)) {
                Set<String> operationNames = getOperationNames(applyData);

                operationNames.add(getString(applyData, OPERATION_NAME));

                return;
            }

            String proxyMethod = getNullableString(applyData, PROXY_METHOD);

            if (proxyMethod == null) {
                proxyEnabled = true;
            } else {
                proxyMethods.add(proxyMethod);
            }
        }

        void remove(RecordedChange change) {
            Map<String, ?> applyData = change.applyData();
            String assetType = change.assetType();

            if (assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_OPERATION)) {
                Set<String> operationNames = getOperationNames(applyData);

                operationNames.remove(getString(applyData, OPERATION_NAME));

                return;
            }

            String proxyMethod = getNullableString(applyData, PROXY_METHOD);

            if (proxyMethod == null) {
                proxyEnabled = false;

                proxyMethods.clear();
            } else {
                proxyMethods.remove(proxyMethod);
            }
        }

        void retarget(long targetConnectionId) {
            connectionId = targetConnectionId;
        }

        AppConnection bind(AppConnectionService appConnectionService, AppInstance target, String bindingKey) {
            return appConnectionService.bind(
                target, bindingKey, connectionId, List.copyOf(actionNames), List.copyOf(toolNames), proxyEnabled,
                proxyEnabled ? List.copyOf(proxyMethods) : List.of());
        }

        private Set<String> getOperationNames(Map<String, ?> applyData) {
            AppOperationType operationType = AppOperationType.valueOf(getString(applyData, OPERATION_TYPE));

            return operationType == AppOperationType.TOOL ? toolNames : actionNames;
        }
    }
}
