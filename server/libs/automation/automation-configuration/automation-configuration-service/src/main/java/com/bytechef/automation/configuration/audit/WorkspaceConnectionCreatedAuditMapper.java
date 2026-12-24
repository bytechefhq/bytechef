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

package com.bytechef.automation.configuration.audit;

import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class WorkspaceConnectionCreatedAuditMapper implements AuditMapper {

    private final ConnectionService connectionService;

    @SuppressFBWarnings("EI")
    public WorkspaceConnectionCreatedAuditMapper(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        ConnectionDTO connectionDTO = (ConnectionDTO) auditInvocation.requireArgument("connectionDTO");
        Map<String, String> data = new LinkedHashMap<>();

        data.put("workspaceId", String.valueOf(auditInvocation.requireArgument("workspaceId")));

        if (auditInvocation.result() instanceof Long connectionId) {
            data.put("connectionId", String.valueOf(connectionId));
        }

        data.put("name", connectionDTO.name());
        data.put("componentName", connectionDTO.componentName());
        data.put("environmentId", String.valueOf(connectionDTO.environmentId()));

        ResourceVisibility visibility = getVisibility(auditInvocation, connectionDTO);

        if (visibility != null) {
            data.put("visibility", visibility.name());
        }

        return data;
    }

    private @Nullable ResourceVisibility getVisibility(AuditInvocation auditInvocation, ConnectionDTO connectionDTO) {
        if (auditInvocation.result() instanceof Long connectionId) {
            return connectionService.fetchConnection(connectionId)
                .map(Connection::getVisibility)
                .orElse(null);
        }

        return connectionDTO.visibility();
    }
}
