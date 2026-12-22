/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpResponseException;
import java.io.IOException;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class GoogleCloudErrors {

    private static final int MAX_MESSAGE_LENGTH = 500;

    private GoogleCloudErrors() {
    }

    /**
     * Whether the same call may succeed later: Google is busy, has a problem of its own or did not answer.
     */
    public static boolean isTransient(Exception exception) {
        return exception instanceof HttpResponseException httpResponseException
            ? RemoteCallRetry.isTransient(httpResponseException.getStatusCode()) : exception instanceof IOException;
    }

    /**
     * The status and Google's own message, which says what is missing: an API to enable, a permission or an image. The
     * full exception text also holds the request URL, so it is not used.
     */
    public static String describe(HttpResponseException exception) {
        String message = null;

        if (exception instanceof GoogleJsonResponseException googleJsonResponseException) {
            GoogleJsonError googleJsonError = googleJsonResponseException.getDetails();

            if (googleJsonError != null) {
                message = googleJsonError.getMessage();
            }
        }

        if (message == null || message.isBlank()) {
            return "HTTP " + exception.getStatusCode();
        }

        if (message.length() > MAX_MESSAGE_LENGTH) {
            message = message.substring(0, MAX_MESSAGE_LENGTH) + "...";
        }

        return "%s (HTTP %d)".formatted(message, exception.getStatusCode());
    }
}
