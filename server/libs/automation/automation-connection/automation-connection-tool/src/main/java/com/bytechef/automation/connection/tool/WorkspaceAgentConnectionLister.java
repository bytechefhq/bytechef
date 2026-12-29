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

package com.bytechef.automation.connection.tool;

import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class WorkspaceAgentConnectionLister implements AgentConnectionLister {

    private final WorkspaceConnectionFacade workspaceConnectionFacade;
    private final PropertyOptionsResolver propertyOptionsResolver;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WorkspaceAgentConnectionLister(
        WorkspaceConnectionFacade workspaceConnectionFacade, PropertyOptionsResolver propertyOptionsResolver) {

        this.workspaceConnectionFacade = workspaceConnectionFacade;
        this.propertyOptionsResolver = propertyOptionsResolver;
    }

    @Override
    public boolean supports(AgentConnectionRequest request) {
        return request.workspaceId() != null;
    }

    @Override
    public List<AgentConnection> listConnections(AgentConnectionRequest request) {
        return propertyOptionsResolver.withUserSecurityContext(
            request.userId(),
            () -> {
                List<ConnectionDTO> connectionDTOs = workspaceConnectionFacade.getConnections(
                    Objects.requireNonNull(request.workspaceId()), request.componentName(),
                    request.connectionVersion(), (long) request.environmentId(), null);

                String currentUserLogin = SecurityUtils.fetchCurrentUserLogin()
                    .orElse(null);

                return connectionDTOs.stream()
                    .map(connectionDTO -> toAgentConnection(connectionDTO, currentUserLogin))
                    .toList();
            });
    }

    private static AgentConnection toAgentConnection(ConnectionDTO connectionDTO, @Nullable String currentUserLogin) {
        boolean ownedByCurrentUser = currentUserLogin != null && currentUserLogin.equals(connectionDTO.createdBy());

        return new AgentConnection(
            connectionDTO.id(), connectionDTO.name(), connectionDTO.environmentId(), connectionDTO.active(),
            connectionDTO.status() == ConnectionStatus.ACTIVE,
            connectionDTO.visibility() == ResourceVisibility.PRIVATE && !ownedByCurrentUser);
    }
}
