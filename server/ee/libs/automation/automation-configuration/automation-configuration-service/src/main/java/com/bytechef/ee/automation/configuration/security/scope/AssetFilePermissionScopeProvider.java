/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security.scope;

import com.bytechef.ee.automation.configuration.security.PermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AssetFilePermissionScopeProvider implements PermissionScopeProvider {

    @Override
    public Set<ScopeDefinition> scopeDefinitions() {
        return Set.of(
            new ScopeDefinition(AssetFilePermissionScope.ASSET_FILE_VIEW, WorkspaceRole.VIEWER),
            new ScopeDefinition(AssetFilePermissionScope.ASSET_FILE_CREATE, WorkspaceRole.EDITOR),
            new ScopeDefinition(AssetFilePermissionScope.ASSET_FILE_EDIT, WorkspaceRole.EDITOR),
            new ScopeDefinition(AssetFilePermissionScope.ASSET_FILE_DELETE, WorkspaceRole.ADMIN));
    }
}
