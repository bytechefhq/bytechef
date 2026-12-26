/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EnvironmentPromotionErrorType extends AbstractErrorType {

    public static final EnvironmentPromotionErrorType SAME_ENVIRONMENT = new EnvironmentPromotionErrorType(100);
    public static final EnvironmentPromotionErrorType ENVIRONMENT_NOT_AVAILABLE =
        new EnvironmentPromotionErrorType(101);
    public static final EnvironmentPromotionErrorType SOURCE_NOT_FOUND = new EnvironmentPromotionErrorType(102);
    public static final EnvironmentPromotionErrorType TARGET_CONNECTION_INVALID =
        new EnvironmentPromotionErrorType(103);
    public static final EnvironmentPromotionErrorType TARGET_NAME_CONFLICT = new EnvironmentPromotionErrorType(104);
    public static final EnvironmentPromotionErrorType UNSUPPORTED_RESOURCE_TYPE =
        new EnvironmentPromotionErrorType(105);
    public static final EnvironmentPromotionErrorType SOURCE_ENVIRONMENT_MISMATCH =
        new EnvironmentPromotionErrorType(106);
    public static final EnvironmentPromotionErrorType PROMOTION_PREVIEW_STALE =
        new EnvironmentPromotionErrorType(107);
    public static final EnvironmentPromotionErrorType TARGET_LINEAGE_CONFLICT =
        new EnvironmentPromotionErrorType(108);
    public static final EnvironmentPromotionErrorType LINK_NOT_SUPPORTED = new EnvironmentPromotionErrorType(109);
    public static final EnvironmentPromotionErrorType LINK_TARGET_INVALID = new EnvironmentPromotionErrorType(110);
    public static final EnvironmentPromotionErrorType PARAMETER_DUPLICATED = new EnvironmentPromotionErrorType(111);

    private EnvironmentPromotionErrorType(int errorKey) {
        super(EnvironmentPromotionErrorType.class, errorKey);
    }
}
