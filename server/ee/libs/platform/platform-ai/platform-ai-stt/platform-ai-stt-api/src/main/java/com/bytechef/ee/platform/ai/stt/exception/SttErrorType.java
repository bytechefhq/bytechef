/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.exception;

import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SttErrorType extends AbstractErrorType {

    public static final SttErrorType API_KEY_NOT_CONFIGURED = new SttErrorType(100);
    public static final SttErrorType API_KEY_REJECTED = new SttErrorType(101);
    public static final SttErrorType RATE_LIMIT_EXCEEDED = new SttErrorType(102);
    public static final SttErrorType TRANSCRIPTION_FAILED = new SttErrorType(103);

    private SttErrorType(int errorKey) {
        super(SttProvider.class, errorKey);
    }
}
