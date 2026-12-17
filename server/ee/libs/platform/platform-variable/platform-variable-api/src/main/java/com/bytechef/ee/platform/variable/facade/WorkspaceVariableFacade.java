/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.facade;

import com.bytechef.ee.platform.variable.domain.Variable;
import java.util.List;

/**
 * @version ee
 */
public interface WorkspaceVariableFacade {

    Variable createWorkspaceVariable(long workspaceId, long environmentId, String name, String value);

    void deleteWorkspaceVariable(long workspaceId, long environmentId, long id);

    List<Variable> getWorkspaceVariables(long workspaceId, long environmentId);

    Variable updateWorkspaceVariable(long workspaceId, long environmentId, long id, String name, String value);
}
