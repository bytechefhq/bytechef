/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.exception;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ScimGroupWorkspaceRoleErrorType extends AbstractErrorType {

    public static final ScimGroupWorkspaceRoleErrorType CUSTOM_ROLE_NOT_FOUND =
        new ScimGroupWorkspaceRoleErrorType(100);
    public static final ScimGroupWorkspaceRoleErrorType DUPLICATE_LINK = new ScimGroupWorkspaceRoleErrorType(101);
    public static final ScimGroupWorkspaceRoleErrorType GROUP_NOT_FOUND = new ScimGroupWorkspaceRoleErrorType(102);
    public static final ScimGroupWorkspaceRoleErrorType ROLE_SELECTION_INVALID =
        new ScimGroupWorkspaceRoleErrorType(103);
    public static final ScimGroupWorkspaceRoleErrorType WORKSPACE_NOT_FOUND = new ScimGroupWorkspaceRoleErrorType(104);

    private ScimGroupWorkspaceRoleErrorType(int errorKey) {
        super(ScimGroupWorkspaceRole.class, errorKey);
    }
}
