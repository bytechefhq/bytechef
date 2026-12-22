/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.automation.configuration.domain.WorkspaceConnection;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.repository.AppConnectionRepository;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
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
public class AppConnectionServiceImpl implements AppConnectionService {

    private final AppConnectionRepository appConnectionRepository;
    private final ConnectionService connectionService;
    private final WorkspaceConnectionService workspaceConnectionService;

    @SuppressFBWarnings("EI")
    public AppConnectionServiceImpl(
        AppConnectionRepository appConnectionRepository, ConnectionService connectionService,
        WorkspaceConnectionService workspaceConnectionService) {

        this.appConnectionRepository = appConnectionRepository;
        this.connectionService = connectionService;
        this.workspaceConnectionService = workspaceConnectionService;
    }

    @Override
    public AppConnection confirm(long appInstanceId, String bindingKey, ConnectionNeed need, long connectionId) {
        String needHash = AppNeedRules.hash(need);

        AppConnection appConnection = appConnectionRepository
            .findByAppInstanceIdAndBindingKeyAndNeedHash(appInstanceId, bindingKey, needHash)
            .orElseGet(AppConnection::new);

        appConnection.setAppInstanceId(appInstanceId);
        appConnection.setBindingKey(bindingKey);
        appConnection.setConnectionId(connectionId);
        appConnection.setNeed(JsonUtils.write(need), needHash);

        return appConnectionRepository.save(appConnection);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConnection> fetchBinding(long appInstanceId, String bindingKey) {
        List<AppConnection> appConnections = appConnectionRepository.findAllByAppInstanceIdAndBindingKeyOrderById(
            appInstanceId, bindingKey);

        return appConnections.isEmpty() ? Optional.empty() : Optional.of(appConnections.getLast());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Connection> getBindableConnections(AppInstance appInstance) {
        Set<Long> workspaceConnectionIds = getWorkspaceConnectionIds(appInstance);

        if (workspaceConnectionIds.isEmpty()) {
            return List.of();
        }

        return connectionService.getConnections(new ArrayList<>(workspaceConnectionIds))
            .stream()
            .filter(connection -> isBindable(appInstance, connection, workspaceConnectionIds))
            .toList();
    }

    @Override
    public void deleteBindings(long appInstanceId) {
        appConnectionRepository.deleteAll(appConnectionRepository.findAllByAppInstanceIdOrderById(appInstanceId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConnection> getBindings(long appInstanceId) {
        return AppConfirmedRows.latestByKey(
            appConnectionRepository.findAllByAppInstanceIdOrderById(appInstanceId), AppConnection::getBindingKey,
            AppConnection::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConnection> getBindingsByConnectionId(long connectionId) {
        return appConnectionRepository.findAllByConnectionId(connectionId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConnection> getConfirmedRows(long appInstanceId) {
        return appConnectionRepository.findAllByAppInstanceIdOrderById(appInstanceId);
    }

    @Override
    public boolean withdraw(long appInstanceId, String bindingKey, String needHash) {
        List<AppConnection> appConnections = appConnectionRepository
            .findAllByAppInstanceIdAndBindingKeyOrderById(appInstanceId, bindingKey)
            .stream()
            .filter(appConnection -> AppHashes.isEqual(needHash, appConnection.getNeedHash()))
            .toList();

        appConnectionRepository.deleteAll(appConnections);

        return !appConnections.isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isBindable(AppInstance appInstance, long connectionId) {
        return isBindable(appInstance.getWorkspaceId(), appInstance.getEnvironment(), connectionId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isBindable(long workspaceId, Environment environment, long connectionId) {
        Optional<Connection> connectionOptional = connectionService.fetchConnection(connectionId);

        return connectionOptional
            .map(connection -> isBindable(
                environment.ordinal(), connection, getWorkspaceConnectionIds(workspaceId)))
            .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isConnectionOfComponent(long connectionId, String componentName) {
        Optional<Connection> connectionOptional = connectionService.fetchConnection(connectionId);

        return connectionOptional
            .map(connection -> componentName.equals(connection.getComponentName()))
            .orElse(false);
    }

    private Set<Long> getWorkspaceConnectionIds(AppInstance appInstance) {
        return getWorkspaceConnectionIds(appInstance.getWorkspaceId());
    }

    private Set<Long> getWorkspaceConnectionIds(long workspaceId) {
        return workspaceConnectionService.getWorkspaceConnections(workspaceId)
            .stream()
            .map(WorkspaceConnection::getConnectionId)
            .collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * A connection is bindable when it is an automation connection in the instance's environment and a member of the
     * instance's workspace. Virtual AI-provider connections have no workspace_connection row, so the membership check
     * excludes them as well. This is the one definition of bindable: confirming enforces it and
     * {@link #getBindableConnections} lists by it.
     */
    private static boolean
        isBindable(AppInstance appInstance, Connection connection, Set<Long> workspaceConnectionIds) {
        return isBindable(appInstance.getEnvironmentId(), connection, workspaceConnectionIds);
    }

    private static boolean isBindable(int environmentId, Connection connection, Set<Long> workspaceConnectionIds) {
        return workspaceConnectionIds.contains(connection.getId()) && connection.getType() == PlatformType.AUTOMATION
            && connection.getEnvironmentId() == environmentId;
    }
}
