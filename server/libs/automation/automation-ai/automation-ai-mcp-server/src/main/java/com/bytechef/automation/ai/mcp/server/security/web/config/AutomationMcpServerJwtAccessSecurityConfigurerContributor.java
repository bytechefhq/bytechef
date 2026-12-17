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

package com.bytechef.automation.ai.mcp.server.security.web.config;

import com.bytechef.automation.ai.mcp.server.security.web.configurer.AutomationMcpServerJwtAccessConfigurer;
import com.bytechef.automation.ai.mcp.server.security.web.filter.AutomationMcpServerJwtAccessFilter;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.facade.PermissionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * @author Ivica Cardic
 */
@Configuration
public class AutomationMcpServerJwtAccessSecurityConfigurerContributor implements SecurityConfigurerContributor {

    private final EnvironmentService environmentService;
    private final McpServerService mcpServerService;
    private final PermissionService permissionService;
    private final WorkspaceMcpServerService workspaceMcpServerService;
    private final PermissionFacade permissionFacade;

    @SuppressFBWarnings("EI")
    public AutomationMcpServerJwtAccessSecurityConfigurerContributor(
        EnvironmentService environmentService, McpServerService mcpServerService, PermissionService permissionService,
        WorkspaceMcpServerService workspaceMcpServerService, PermissionFacade permissionFacade) {

        this.environmentService = environmentService;
        this.mcpServerService = mcpServerService;
        this.permissionService = permissionService;
        this.workspaceMcpServerService = workspaceMcpServerService;
        this.permissionFacade = permissionFacade;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T getSecurityConfigurerAdapter() {
        return (T) new AutomationMcpServerJwtAccessConfigurer(
            new AutomationMcpServerJwtAccessFilter(
                environmentService, mcpServerService, permissionService, workspaceMcpServerService, permissionFacade));
    }
}
