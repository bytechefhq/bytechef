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

import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnection;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnectionRequest;
import com.bytechef.ai.tool.connection.WorkspaceConnectionLister;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class WorkspaceConnectionListerImpl implements WorkspaceConnectionLister {

    private final WorkspaceAgentConnectionLister workspaceAgentConnectionLister;

    WorkspaceConnectionListerImpl(
        WorkspaceConnectionFacade workspaceConnectionFacade, PropertyOptionsResolver propertyOptionsResolver) {

        this.workspaceAgentConnectionLister = new WorkspaceAgentConnectionLister(
            workspaceConnectionFacade, propertyOptionsResolver);
    }

    @Override
    public List<AgentConnection> listConnections(AgentConnectionRequest request) {
        return workspaceAgentConnectionLister.listConnections(request);
    }
}
