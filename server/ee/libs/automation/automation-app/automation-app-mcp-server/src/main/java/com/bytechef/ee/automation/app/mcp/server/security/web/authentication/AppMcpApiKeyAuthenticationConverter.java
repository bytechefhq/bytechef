/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.authentication;

import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.web.mcp.AbstractMcpApiKeyAuthenticationConverter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Matcher;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppMcpApiKeyAuthenticationConverter extends AbstractMcpApiKeyAuthenticationConverter {

    public AppMcpApiKeyAuthenticationConverter(EnvironmentService environmentService) {
        super(environmentService, "/api/management/");
    }

    @Override
    protected @Nullable String extractServerSecretKey(HttpServletRequest request) {
        String servletPath = request.getServletPath();

        if (AppMcpEndpoint.CANONICAL_PATH.equals(servletPath)) {
            return null;
        }

        Matcher matcher = AppMcpEndpoint.SECRET_KEY_PATH_PATTERN.matcher(servletPath);

        if (!matcher.matches()) {
            throw new BadCredentialsException("Invalid MCP server secret key");
        }

        return matcher.group(1);
    }
}
