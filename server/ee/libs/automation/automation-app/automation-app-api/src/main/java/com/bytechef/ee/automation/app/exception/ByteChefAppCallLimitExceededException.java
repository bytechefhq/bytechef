/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.exception;

import com.bytechef.exception.ConfigurationException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ByteChefAppCallLimitExceededException extends ConfigurationException {

    private final long retryAfterSeconds;

    public ByteChefAppCallLimitExceededException(long retryAfterSeconds) {
        this("Too many calls, try again later", retryAfterSeconds);
    }

    public ByteChefAppCallLimitExceededException(String message, long retryAfterSeconds) {
        super(message, AppErrorType.APP_CALL_LIMIT_EXCEEDED);

        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
