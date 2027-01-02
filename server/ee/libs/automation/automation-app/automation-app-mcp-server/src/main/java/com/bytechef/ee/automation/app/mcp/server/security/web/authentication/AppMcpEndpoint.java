/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.authentication;

import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.tenant.domain.TenantKey;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppMcpEndpoint implements McpEndpoint {

    public static final String CANONICAL_PATH = "/api/management/mcp/apps";
    public static final Pattern SECRET_KEY_PATH_PATTERN = Pattern.compile("^/api/management/([^/]+)/mcp/apps$");

    private static final String NAME = "Apps in Claude";
    private static final Pattern RESOURCE_PATTERN = Pattern.compile("/api/management(?:/mcp|/[^/]+/mcp)/apps/?$");
    private static final String SCOPE = "mcp:apps";

    @Override
    public boolean matches(String path) {
        if (CANONICAL_PATH.equals(path)) {
            return true;
        }

        Matcher matcher = SECRET_KEY_PATH_PATTERN.matcher(path);

        return matcher.matches();
    }

    @Override
    public String getScope() {
        return SCOPE;
    }

    @Override
    public Optional<String> resolveTenantId(String path) {
        if (CANONICAL_PATH.equals(path)) {
            return Optional.empty();
        }

        Matcher matcher = SECRET_KEY_PATH_PATTERN.matcher(path);

        if (!matcher.matches()) {
            throw new IllegalArgumentException("Apps MCP server secret key not found");
        }

        TenantKey tenantKey = TenantKey.parse(matcher.group(1));

        return Optional.of(tenantKey.getTenantId());
    }

    @Override
    public Optional<String> resolveResourceName(String resource) {
        Matcher matcher = RESOURCE_PATTERN.matcher(resource);

        return matcher.find() ? Optional.of(NAME) : Optional.empty();
    }
}
