/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.exception;

import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GuardrailsViolationException extends GuardrailsException {

    private static final long serialVersionUID = 1L;

    public GuardrailsViolationException(String message) {
        super(message);
    }

    public GuardrailsViolationException(String message, Throwable cause) {
        super(message, cause);
    }
}
