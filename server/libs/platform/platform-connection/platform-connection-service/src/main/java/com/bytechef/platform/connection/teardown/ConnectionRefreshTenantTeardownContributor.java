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

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Cancels the scheduled OAuth2 token refreshes of the tenant's connections.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnMultiTenant
public class ConnectionRefreshTenantTeardownContributor implements TenantTeardownContributor {

    private final ConnectionLifecycleFacade connectionLifecycleFacade;
    private final ConnectionService connectionService;

    @SuppressFBWarnings("EI")
    public ConnectionRefreshTenantTeardownContributor(
        ConnectionLifecycleFacade connectionLifecycleFacade, ConnectionService connectionService) {

        this.connectionLifecycleFacade = connectionLifecycleFacade;
        this.connectionService = connectionService;
    }

    @Override
    public List<String> tearDown() {
        String tenantId = TenantContext.getCurrentTenantId();
        List<String> failures = new ArrayList<>();

        for (PlatformType platformType : PlatformType.values()) {
            for (Connection connection : connectionService.getConnections(platformType)) {
                long connectionId = Objects.requireNonNull(connection.getId(), "id");

                try {
                    connectionLifecycleFacade.deleteScheduledConnectionRefresh(connectionId, tenantId);
                } catch (RuntimeException runtimeException) {
                    failures.add("token refresh of connection " + connectionId + ": " + runtimeException.getMessage());
                }
            }
        }

        return failures;
    }
}
