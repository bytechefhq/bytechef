/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppPreviewChoices(
    AppNeedChoices needChoices, @Nullable Long workflowProjectDeploymentId, boolean workflowProjectDeploymentKept,
    @Nullable String acceptedNeedsSha256) {
}
