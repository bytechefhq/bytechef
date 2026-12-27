/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.PlatformType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserRunResolver {

    /**
     * @param actionContext the context of the running action
     * @return the connected user the job belongs to, or empty when the job is not a connected user's (another platform
     *         type, or an administrator's own project)
     */
    default Optional<ConnectedUserRun> resolve(ActionContextAware actionContext) {
        return resolve(
            actionContext.getWorkflowId(), actionContext.getPlatformType(), actionContext.isEditorEnvironment(),
            actionContext.getJobPrincipalId());
    }

    Optional<ConnectedUserRun> resolve(
        @Nullable String workflowId, @Nullable PlatformType platformType, boolean editorEnvironment,
        @Nullable Long jobPrincipalId);
}
