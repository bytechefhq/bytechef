/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ProjectDeploymentPromotionErrorType extends AbstractErrorType {

    public static final ProjectDeploymentPromotionErrorType SYNTHETIC_DEPLOYMENT_NOT_PROMOTABLE =
        new ProjectDeploymentPromotionErrorType(100);

    private ProjectDeploymentPromotionErrorType(int errorKey) {
        super(ProjectDeploymentPromotionErrorType.class, errorKey);
    }
}
