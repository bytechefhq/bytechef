/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception;

import org.jspecify.annotations.Nullable;

/**
 * The metadata or the keys of a trusted login can't be read, so its tokens can be neither accepted nor rejected. It is
 * deliberately not an authentication exception: the request is answered with 503, because a 401 would make an agent
 * throw away a token that is still good.
 *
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
