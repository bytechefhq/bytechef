/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.security;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class TestConnectedUserAuthentication extends AbstractAuthenticationToken
    implements ConnectedUserAuthentication {

    private final boolean apiKeyAuthenticated;
    private final boolean connectionDialogAllowed;
    private final long connectedUserId;
    private final long environmentId;
    private final String externalUserId;
    private final @Nullable Long mcpServerId;

    public TestConnectedUserAuthentication(
        String externalUserId, long connectedUserId, long environmentId, boolean authenticated) {

        this(externalUserId, connectedUserId, environmentId, authenticated, false, true, null);
    }

    private TestConnectedUserAuthentication(
        String externalUserId, long connectedUserId, long environmentId, boolean authenticated,
        boolean apiKeyAuthenticated, boolean connectionDialogAllowed, @Nullable Long mcpServerId) {

        super(List.of());

        this.apiKeyAuthenticated = apiKeyAuthenticated;
        this.connectionDialogAllowed = connectionDialogAllowed;
        this.connectedUserId = connectedUserId;
        this.environmentId = environmentId;
        this.externalUserId = externalUserId;
        this.mcpServerId = mcpServerId;

        setAuthenticated(authenticated);
    }

    public static TestConnectedUserAuthentication apiKey(String externalUserId) {
        return new TestConnectedUserAuthentication(externalUserId, 1L, 2L, true, true, true, null);
    }

    public static TestConnectedUserAuthentication withoutConnectionDialog(String externalUserId) {
        return new TestConnectedUserAuthentication(externalUserId, 1L, 2L, true, false, false, null);
    }

    public static TestConnectedUserAuthentication fromMcpServer(String externalUserId, long mcpServerId) {
        return new TestConnectedUserAuthentication(externalUserId, 1L, 2L, true, false, true, mcpServerId);
    }

    public static TestConnectedUserAuthentication of(String externalUserId) {
        return new TestConnectedUserAuthentication(externalUserId, 1L, 2L, true);
    }

    @Override
    public boolean apiKeyAuthenticated() {
        return apiKeyAuthenticated;
    }

    @Override
    public boolean connectionDialogAllowed() {
        return connectionDialogAllowed;
    }

    @Override
    public long connectedUserId() {
        return connectedUserId;
    }

    @Override
    public long environmentId() {
        return environmentId;
    }

    @Override
    public String externalUserId() {
        return externalUserId;
    }

    @Override
    public @Nullable Long mcpServerId() {
        return mcpServerId;
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    @Override
    public Object getPrincipal() {
        return externalUserId;
    }
}
