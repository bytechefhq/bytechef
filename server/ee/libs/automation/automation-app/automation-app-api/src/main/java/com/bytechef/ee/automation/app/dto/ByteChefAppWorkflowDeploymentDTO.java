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
public record ByteChefAppWorkflowDeploymentDTO(
    Outcome outcome, @Nullable String message, ByteChefAppBuilderStateDTO state) {

    public enum Outcome {

        DEPLOYED, DEPLOYMENT_NEEDS_APPROVAL, NOTHING_TO_DEPLOY, PUBLISH_NEEDS_APPROVAL
    }
}
