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

package com.bytechef.platform.connection.teardown;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ConnectionRefreshTenantTeardownContributorTest {

    private final ConnectionLifecycleFacade connectionLifecycleFacade = mock(ConnectionLifecycleFacade.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final ConnectionRefreshTenantTeardownContributor connectionRefreshTenantTeardownContributor =
        new ConnectionRefreshTenantTeardownContributor(connectionLifecycleFacade, connectionService);

    @Test
    void testTearDownCancelsTheRefreshOfEachConnection() {
        List<Connection> automationConnections = List.of(connection(1L), connection(2L));
        List<Connection> embeddedConnections = List.of(connection(3L));

        when(connectionService.getConnections(PlatformType.AUTOMATION)).thenReturn(automationConnections);
        when(connectionService.getConnections(PlatformType.EMBEDDED)).thenReturn(embeddedConnections);

        doThrow(new IllegalStateException("scheduler is down"))
            .when(connectionLifecycleFacade)
            .deleteScheduledConnectionRefresh(1L, "000001");

        List<String> failures = TenantContext.callWithTenantId(
            "000001", connectionRefreshTenantTeardownContributor::tearDown);

        assertThat(failures).containsExactly("token refresh of connection 1: scheduler is down");

        verify(connectionLifecycleFacade).deleteScheduledConnectionRefresh(2L, "000001");
        verify(connectionLifecycleFacade).deleteScheduledConnectionRefresh(3L, "000001");
    }

    private static Connection connection(long id) {
        Connection connection = mock(Connection.class);

        when(connection.getId()).thenReturn(id);

        return connection;
    }
}
