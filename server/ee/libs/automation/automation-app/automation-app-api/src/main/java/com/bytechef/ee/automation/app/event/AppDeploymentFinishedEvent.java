/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.event;

import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;

/**
 * Published by the app deployment service once, when a deployment reaches a terminal status.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppDeploymentFinishedEvent(
    long appInstanceId, long appDeploymentId, long appVersionId, AppDeploymentStatus status) {
}
