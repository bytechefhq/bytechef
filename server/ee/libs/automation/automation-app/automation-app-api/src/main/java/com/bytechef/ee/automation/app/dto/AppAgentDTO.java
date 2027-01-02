/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppAgentDTO(
    String key, UUID projectUuid, @Nullable String projectName, String workflowUuid, @Nullable Long projectDeploymentId,
    boolean usedAsWorkflow, AppAgentAbilitiesDTO abilities) {
}
