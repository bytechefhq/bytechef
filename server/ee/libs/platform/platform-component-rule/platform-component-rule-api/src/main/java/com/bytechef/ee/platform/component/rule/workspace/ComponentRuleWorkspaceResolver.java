/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.workspace;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentRuleWorkspaceResolver {

    @Nullable
    Long fetchJobPrincipalWorkspaceId(long jobPrincipalId);

    @Nullable
    Long fetchWorkflowWorkspaceId(String workflowId);
}
