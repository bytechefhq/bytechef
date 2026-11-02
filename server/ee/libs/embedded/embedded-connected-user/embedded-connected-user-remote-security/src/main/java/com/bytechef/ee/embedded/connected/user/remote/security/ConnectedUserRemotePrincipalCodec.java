/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.remote.security;

import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.ee.remote.grpc.interceptor.GrpcMetadataKeys;
import com.bytechef.ee.remote.grpc.security.RemoteCredentialMetadata;
import com.bytechef.ee.remote.grpc.security.RemotePrincipalCodec;
import com.bytechef.platform.security.web.authentication.CredentialType;
import io.grpc.Metadata;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

/**
 * @version ee
 */
@Component
public class ConnectedUserRemotePrincipalCodec implements RemotePrincipalCodec {

    static final Metadata.Key<String> API_KEY_AUTHENTICATED =
        Metadata.Key.of("x-bytechef-api-key-authenticated", Metadata.ASCII_STRING_MARSHALLER);

    static final Metadata.Key<String> CONNECTED_USER_ID =
        Metadata.Key.of("x-bytechef-connected-user-id", Metadata.ASCII_STRING_MARSHALLER);

    static final Metadata.Key<String> MCP_SERVER_ID =
        Metadata.Key.of("x-bytechef-mcp-server-id", Metadata.ASCII_STRING_MARSHALLER);

    static final String PRINCIPAL_KIND = "connected-user";

    @Override
    public String getPrincipalKind() {
        return PRINCIPAL_KIND;
    }

    @Override
    public boolean supports(Authentication authentication) {
        return authentication instanceof ConnectedUserAuthentication;
    }

    @Override
    public boolean encode(Authentication authentication, Metadata metadata) {
        ConnectedUserAuthentication connectedUserAuthentication = (ConnectedUserAuthentication) authentication;

        String externalUserId = connectedUserAuthentication.externalUserId();

        if (externalUserId == null) {
            return false;
        }

        metadata.put(GrpcMetadataKeys.USER_LOGIN, externalUserId.getBytes(StandardCharsets.UTF_8));
        metadata.put(CONNECTED_USER_ID, String.valueOf(connectedUserAuthentication.connectedUserId()));
        metadata.put(GrpcMetadataKeys.ENVIRONMENT_ID, String.valueOf(connectedUserAuthentication.environmentId()));
        metadata.put(API_KEY_AUTHENTICATED, String.valueOf(connectedUserAuthentication.apiKeyAuthenticated()));

        Long mcpServerId = connectedUserAuthentication.mcpServerId();

        if (mcpServerId != null) {
            metadata.put(MCP_SERVER_ID, String.valueOf(mcpServerId));
        }

        return true;
    }

    @Override
    public @Nullable Authentication decode(String login, Metadata metadata) {
        String apiKeyAuthenticated = metadata.get(API_KEY_AUTHENTICATED);
        Long connectedUserId = parseLong(metadata.get(CONNECTED_USER_ID));
        CredentialType credentialType = RemoteCredentialMetadata.getCredentialType(metadata);
        Long environmentId = parseLong(metadata.get(GrpcMetadataKeys.ENVIRONMENT_ID));
        Long mcpServerId = parseLong(metadata.get(MCP_SERVER_ID));

        if (connectedUserId == null || credentialType == null || environmentId == null ||
            !("true".equals(apiKeyAuthenticated) || "false".equals(apiKeyAuthenticated))) {

            return null;
        }

        if (mcpServerId == null && metadata.containsKey(MCP_SERVER_ID)) {
            return null;
        }

        return new RemoteConnectedUserAuthenticationToken(
            environmentId, connectedUserId, new User(login, "", List.of()), Boolean.parseBoolean(apiKeyAuthenticated),
            credentialType, RemoteCredentialMetadata.getPlatformType(metadata), mcpServerId);
    }

    private static @Nullable Long parseLong(@Nullable String value) {
        if (value == null) {
            return null;
        }

        try {
            return Long.parseLong(value);
        } catch (NumberFormatException numberFormatException) {
            return null;
        }
    }
}
