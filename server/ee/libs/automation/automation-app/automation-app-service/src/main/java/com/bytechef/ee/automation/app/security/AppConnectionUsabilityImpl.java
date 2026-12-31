/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * The one test of whether the caller could bind a connection to an app instance today: the connection is bindable in
 * the instance's workspace and environment, its credentials are valid and the caller holds {@code CONNECTION_EDIT} on
 * it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppConnectionUsabilityImpl implements AppConnectionUsability {

    private static final String CONNECTION = "Connection";
    private static final String CONNECTION_EDIT = "CONNECTION_EDIT";

    private final AppConnectionService appConnectionService;
    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public AppConnectionUsabilityImpl(AppConnectionService appConnectionService, PermissionService permissionService) {
        this.appConnectionService = appConnectionService;
        this.permissionService = permissionService;
    }

    /**
     * Whether the connection's credentials are valid and the caller holds {@code CONNECTION_EDIT} on it.
     */
    @Override
    public boolean isUsable(long connectionId, @Nullable CredentialStatus credentialStatus) {
        return credentialStatus == CredentialStatus.VALID &&
            permissionService.hasResourceScope(connectionId, CONNECTION, CONNECTION_EDIT);
    }

    /**
     * Whether the connection is bindable to an instance of the workspace and environment and usable by the caller.
     */
    @Override
    public boolean isBindableAndUsable(long workspaceId, Environment environment, Connection connection) {
        long connectionId = connection.getId();

        return appConnectionService.isBindable(workspaceId, environment, connectionId) &&
            isUsable(connectionId, connection.getCredentialStatus());
    }
}
