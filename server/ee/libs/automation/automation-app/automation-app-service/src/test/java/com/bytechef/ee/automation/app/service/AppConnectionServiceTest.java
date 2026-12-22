/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.WorkspaceConnection;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.repository.AppConnectionRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppConnectionServiceTest {

    @Mock
    private AppConnectionRepository appConnectionRepository;

    @Mock
    private ConnectionService connectionService;

    @Mock
    private WorkspaceConnectionService workspaceConnectionService;

    private AppConnectionServiceImpl appConnectionService;

    @BeforeEach
    void beforeEach() {
        appConnectionService = new AppConnectionServiceImpl(
            appConnectionRepository, connectionService, workspaceConnectionService);
    }

    @Test
    void getBindableConnectionsReturnsOnlyWhatBindWouldAccept() {
        when(workspaceConnectionService.getWorkspaceConnections(7L))
            .thenReturn(List.of(new WorkspaceConnection(5L, 7L), new WorkspaceConnection(6L, 7L),
                new WorkspaceConnection(8L, 7L)));
        when(connectionService.getConnections(List.of(5L, 6L, 8L)))
            .thenReturn(List.of(
                connection(5L, Environment.PRODUCTION, PlatformType.AUTOMATION),
                connection(6L, Environment.STAGING, PlatformType.AUTOMATION),
                connection(8L, Environment.PRODUCTION, PlatformType.EMBEDDED)));

        assertThat(appConnectionService.getBindableConnections(appInstance(7L, Environment.PRODUCTION)))
            .extracting(Connection::getId)
            .containsExactly(5L);
    }

    @Test
    void getBindableConnectionsIsEmptyWhenTheWorkspaceHasNoConnections() {
        when(workspaceConnectionService.getWorkspaceConnections(7L)).thenReturn(List.of());

        assertThat(appConnectionService.getBindableConnections(appInstance(7L, Environment.PRODUCTION))).isEmpty();
    }

    @Test
    void testDeleteBindingsDeletesEveryBindingOfTheInstance() {
        List<AppConnection> bindings = List.of(new AppConnection(), new AppConnection());

        when(appConnectionRepository.findAllByAppInstanceIdOrderById(1L)).thenReturn(bindings);

        appConnectionService.deleteBindings(1L);

        verify(appConnectionRepository).deleteAll(bindings);
    }

    @Test
    void testIsBindableInWorkspaceAndEnvironmentWithoutAnInstance() {
        when(workspaceConnectionService.getWorkspaceConnections(7L))
            .thenReturn(List.of(new WorkspaceConnection(5L, 7L)));
        when(connectionService.fetchConnection(5L))
            .thenReturn(Optional.of(connection(5L, Environment.PRODUCTION, PlatformType.AUTOMATION)));

        assertThat(appConnectionService.isBindable(7L, Environment.PRODUCTION, 5L)).isTrue();
        assertThat(appConnectionService.isBindable(7L, Environment.STAGING, 5L)).isFalse();
        assertThat(appConnectionService.isBindable(8L, Environment.PRODUCTION, 5L)).isFalse();
    }

    private static AppInstance appInstance(long workspaceId, Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(1L);
        appInstance.setWorkspaceId(workspaceId);
        appInstance.setEnvironment(environment);

        return appInstance;
    }

    private static Connection connection(long id, Environment environment, PlatformType type) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setEnvironmentId(environment.ordinal());
        connection.setType(type);
        connection.setComponentName("salesforce");
        connection.setConnectionVersion(1);

        return connection;
    }
}
