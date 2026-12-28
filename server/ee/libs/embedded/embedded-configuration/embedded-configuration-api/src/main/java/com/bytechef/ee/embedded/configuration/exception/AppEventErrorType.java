/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.exception;

import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppEventErrorType extends AbstractErrorType {

    public static final AppEventErrorType NAME_ALREADY_USED = new AppEventErrorType(100);
    public static final AppEventErrorType INVALID_NAME = new AppEventErrorType(101);
    public static final AppEventErrorType EVENT_NOT_FOUND = new AppEventErrorType(102);
    public static final AppEventErrorType PAYLOAD_CONFLICT = new AppEventErrorType(103);

    private AppEventErrorType(int errorKey) {
        super(AppEvent.class, errorKey);
    }
}
