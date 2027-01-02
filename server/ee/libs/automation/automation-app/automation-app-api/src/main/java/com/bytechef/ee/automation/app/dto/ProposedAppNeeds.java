/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ProposedAppNeeds(
    AppNeeds needs, ByteChefAppPlanDTO plan, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId) {
}
