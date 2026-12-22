/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch.exception;

import java.io.IOException;

/**
 * An answer from Azure that is not a success.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class AzureServiceException extends IOException {

    private static final long serialVersionUID = 1L;

    private final int statusCode;

    public AzureServiceException(String description, int statusCode) {
        super("%s (HTTP %d)".formatted(description, statusCode));

        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
