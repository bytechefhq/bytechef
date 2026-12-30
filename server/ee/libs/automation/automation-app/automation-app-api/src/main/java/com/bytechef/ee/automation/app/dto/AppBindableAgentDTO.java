/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppBindableAgentDTO(
    @Nullable Long projectDeploymentId, @Nullable String projectDeploymentName, long projectId, String projectUuid,
    String projectName, String workflowUuid, String label) {
}
