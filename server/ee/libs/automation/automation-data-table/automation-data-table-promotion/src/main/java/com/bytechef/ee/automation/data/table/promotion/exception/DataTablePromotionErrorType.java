/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.data.table.promotion.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class DataTablePromotionErrorType extends AbstractErrorType {

    public static final DataTablePromotionErrorType SCHEMA_CHANGE_FAILED = new DataTablePromotionErrorType(100);

    private DataTablePromotionErrorType(int errorKey) {
        super(DataTablePromotionErrorType.class, errorKey);
    }
}
