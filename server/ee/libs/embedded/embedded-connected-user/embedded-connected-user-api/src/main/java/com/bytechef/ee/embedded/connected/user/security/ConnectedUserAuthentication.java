/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.security;

import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserAuthentication extends NonPlatformUserAuthentication {

    long connectedUserId();

    String externalUserId();

    long environmentId();

    default boolean apiKeyAuthenticated() {
        return false;
    }

    /**
     * Returns the {@code connectionDialogAllowed} claim of the embed JWT, {@code true} when the token has none.
     */
    default boolean connectionDialogAllowed() {
        return true;
    }

    /**
     * Returns the MCP server whose tool gave the user the connect link they came with, {@code null} when they did not
     * come from one.
     */
    default @Nullable Long mcpServerId() {
        return null;
    }
}
