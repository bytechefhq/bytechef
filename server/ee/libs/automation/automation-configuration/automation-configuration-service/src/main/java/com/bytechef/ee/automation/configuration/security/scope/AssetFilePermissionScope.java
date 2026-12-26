/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security.scope;

import com.bytechef.automation.configuration.security.constant.PermissionScopeType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AssetFilePermissionScope implements PermissionScopeType {

    ASSET_FILE_VIEW,
    ASSET_FILE_CREATE,
    ASSET_FILE_EDIT,
    ASSET_FILE_DELETE
}
