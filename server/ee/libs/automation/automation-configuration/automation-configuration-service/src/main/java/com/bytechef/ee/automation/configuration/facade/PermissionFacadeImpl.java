/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.facade.PermissionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service("com.bytechef.ee.automation.configuration.facade.PermissionFacade")
@ConditionalOnEEVersion
public class PermissionFacadeImpl implements PermissionFacade {

    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public PermissionFacadeImpl(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public Set<String> getMyEmbeddedScopes(@Nullable Environment environment) {
        return permissionService.getMyEmbeddedScopes(environment);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public String getMyWorkspaceRole(long workspaceId) {
        return permissionService.getMyWorkspaceRole(workspaceId);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public Set<String> getMyWorkspaceScopes(long workspaceId) {
        return permissionService.getMyWorkspaceScopes(workspaceId);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment) {
        return permissionService.getMyWorkspaceScopes(workspaceId, environment);
    }
}
