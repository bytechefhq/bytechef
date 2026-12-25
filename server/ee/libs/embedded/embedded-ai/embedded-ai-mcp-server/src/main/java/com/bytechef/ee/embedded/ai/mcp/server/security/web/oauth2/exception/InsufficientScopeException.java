/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception;

import org.springframework.security.core.AuthenticationException;

/**
 * A valid token of a trusted login that lacks the scope of embedded MCP servers.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class InsufficientScopeException extends AuthenticationException {

    public InsufficientScopeException(String message) {
        super(message);
    }
}
