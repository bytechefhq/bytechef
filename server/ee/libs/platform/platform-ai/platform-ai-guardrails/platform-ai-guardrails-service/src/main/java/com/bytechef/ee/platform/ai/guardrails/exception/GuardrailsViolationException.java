/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.exception;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GuardrailsViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public GuardrailsViolationException(String message) {
        super(message);
    }
}
