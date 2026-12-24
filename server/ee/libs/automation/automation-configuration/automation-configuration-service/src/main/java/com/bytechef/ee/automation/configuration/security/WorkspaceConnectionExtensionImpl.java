/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security;

import com.bytechef.automation.configuration.security.WorkspaceConnectionExtension;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceConnectionExtensionImpl implements WorkspaceConnectionExtension {

    private static final String CONNECTION = "Connection";

    private final ConnectionService connectionService;
    private final ResourceGrantService resourceGrantService;

    @SuppressFBWarnings("EI")
    public WorkspaceConnectionExtensionImpl(
        ConnectionService connectionService, ResourceGrantService resourceGrantService) {

        this.connectionService = connectionService;
        this.resourceGrantService = resourceGrantService;
    }

    @Override
    public void beforeDelete(long connectionId) {
        resourceGrantService.deleteGrants(CONNECTION, connectionId);
    }

    @Override
    public List<Long> getSharedConnectionIds() {
        return CollectionUtils.map(
            connectionService.getConnectionsByVisibility(ResourceVisibility.ORGANIZATION, PlatformType.AUTOMATION),
            Connection::getId);
    }
}
