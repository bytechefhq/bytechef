/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.security.web.authentication.CredentialType;
import java.util.List;
import org.springframework.security.core.userdetails.User;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserRunAuthentication extends AbstractApiKeyAuthenticationToken
    implements ConnectedUserAuthentication {

    private final long connectedUserId;
    private final String externalUserId;

    private ConnectedUserRunAuthentication(long environmentId, long connectedUserId, User user) {
        super(environmentId, user);

        this.connectedUserId = connectedUserId;
        this.externalUserId = user.getUsername();
    }

    public static ConnectedUserRunAuthentication of(ConnectedUserRun connectedUserRun) {
        Environment environment = connectedUserRun.environment();

        User user = new User(connectedUserRun.externalUserId(), "", List.of());

        return new ConnectedUserRunAuthentication(environment.ordinal(), connectedUserRun.connectedUserId(), user);
    }

    @Override
    public long connectedUserId() {
        return connectedUserId;
    }

    @Override
    public Long getConnectedUserId() {
        return connectedUserId;
    }

    @Override
    public String externalUserId() {
        return externalUserId;
    }

    @Override
    public long environmentId() {
        return getEnvironmentId();
    }

    @Override
    public CredentialType getCredentialType() {
        return CredentialType.EMBEDDED_API_KEY;
    }

    @Override
    public PlatformType getPlatformType() {
        return PlatformType.EMBEDDED;
    }
}
