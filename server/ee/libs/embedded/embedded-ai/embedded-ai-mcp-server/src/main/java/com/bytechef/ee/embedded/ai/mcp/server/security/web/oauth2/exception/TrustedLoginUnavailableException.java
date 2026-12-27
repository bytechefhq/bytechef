/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TrustedLoginUnavailableException extends RuntimeException {

    public TrustedLoginUnavailableException(String message) {
        super(message);
    }

    public TrustedLoginUnavailableException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
