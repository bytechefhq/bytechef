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

package com.bytechef.platform.configuration.security;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component("mcpComponentConnectionAccess")
public class McpComponentConnectionAccess {

    private final ObjectProvider<McpComponentConnectionAccessResolver> mcpComponentConnectionAccessResolvers;

    @SuppressFBWarnings("EI")
    public McpComponentConnectionAccess(
        ObjectProvider<McpComponentConnectionAccessResolver> mcpComponentConnectionAccessResolvers) {

        this.mcpComponentConnectionAccessResolvers = mcpComponentConnectionAccessResolvers;
    }

    public boolean isMcpComponentConnection(
        long mcpComponentId, String componentName, int componentVersion, long connectionId) {

        return mcpComponentConnectionAccessResolvers.orderedStream()
            .anyMatch(resolver -> resolver.isMcpComponentConnection(
                mcpComponentId, componentName, componentVersion, connectionId));
    }

    public boolean isMcpServerConnection(long mcpServerId, long connectionId) {
        return mcpComponentConnectionAccessResolvers.orderedStream()
            .anyMatch(resolver -> resolver.isMcpServerConnection(mcpServerId, connectionId));
    }
}
