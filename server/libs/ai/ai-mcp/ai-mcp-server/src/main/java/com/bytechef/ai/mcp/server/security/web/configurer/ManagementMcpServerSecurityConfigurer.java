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

package com.bytechef.ai.mcp.server.security.web.configurer;

import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpServerApiKeyAuthenticationProvider;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.mcp.McpApiKeyAuthenticationConverter;
import com.bytechef.platform.security.web.mcp.McpApiKeyHttpConfigurer;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public class ManagementMcpServerSecurityConfigurer extends McpApiKeyHttpConfigurer {

    private static final Pattern MCP_SERVER_SECRET_PATTERN = Pattern.compile("/api/management/([^/]+)/mcp");
    private static final String PATH_PATTERN = "^/api/management(/[^/]+)?/mcp$";
    private static final String TENANTLESS_PATH = "/api/management/mcp";

    public ManagementMcpServerSecurityConfigurer(
        ApiKeyService apiKeyService, AuthorityService authorityService, EnvironmentService environmentService,
        PermissionService permissionService, PropertyService propertyService, UserService userService,
        WorkspaceApiKeyService workspaceApiKeyService) {

        super(
            PATH_PATTERN, MCP_SERVER_SECRET_PATTERN, TENANTLESS_PATH,
            new McpApiKeyAuthenticationConverter(environmentService, "/api/management/"),
            new ManagementMcpServerApiKeyAuthenticationProvider(
                apiKeyService, authorityService, permissionService, propertyService, userService,
                workspaceApiKeyService),
            AUTHENTICATED_TYPES);
    }
}
