/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import org.apache.commons.lang3.StringUtils;

/**
 * The public addresses of an embedded MCP server. They are always built from {@code bytechef.public-url} and never from
 * the request, because a {@code Host} header must not decide which audience a token needs.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
final class EmbeddedMcpServerUrls {

    private EmbeddedMcpServerUrls() {
    }

    static String getProtectedResourceMetadataUrl(String publicUrl, String mcpServerSecretKey) {
        return StringUtils.removeEnd(publicUrl, "/") + "/.well-known/oauth-protected-resource" +
            getPath(mcpServerSecretKey);
    }

    static String getUrl(String publicUrl, String mcpServerSecretKey) {
        return StringUtils.removeEnd(publicUrl, "/") + getPath(mcpServerSecretKey);
    }

    private static String getPath(String mcpServerSecretKey) {
        return "/api/embedded/" + mcpServerSecretKey + "/mcp";
    }
}
