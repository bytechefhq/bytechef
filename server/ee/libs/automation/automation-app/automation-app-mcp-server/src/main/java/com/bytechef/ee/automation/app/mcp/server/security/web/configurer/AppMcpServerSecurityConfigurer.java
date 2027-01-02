/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.configurer;

import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpServerApiKeyAuthenticationProvider;
import com.bytechef.ai.mcp.server.spi.McpApiKeyWorkspaceResolver;
import com.bytechef.ee.automation.app.mcp.server.security.web.authentication.AppMcpApiKeyAuthenticationConverter;
import com.bytechef.ee.automation.app.mcp.server.security.web.authentication.AppMcpEndpoint;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.mcp.McpApiKeyHttpConfigurer;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppMcpServerSecurityConfigurer extends McpApiKeyHttpConfigurer {

    private static final String PATH_PATTERN = "^/api/management(/[^/]+)?/mcp/apps$";

    public AppMcpServerSecurityConfigurer(
        ApiKeyService apiKeyService, AuthorityService authorityService, EnvironmentService environmentService,
        McpApiKeyWorkspaceResolver mcpApiKeyWorkspaceResolver, PropertyService propertyService,
        UserService userService) {

        super(
            PATH_PATTERN, AppMcpEndpoint.SECRET_KEY_PATH_PATTERN, AppMcpEndpoint.CANONICAL_PATH,
            new AppMcpApiKeyAuthenticationConverter(environmentService),
            new ManagementMcpServerApiKeyAuthenticationProvider(
                apiKeyService, authorityService, propertyService, userService, mcpApiKeyWorkspaceResolver),
            AUTHENTICATED_TYPES);
    }
}
