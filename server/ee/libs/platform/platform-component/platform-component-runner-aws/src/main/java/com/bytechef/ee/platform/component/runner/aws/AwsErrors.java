/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws;

import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import java.io.IOException;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.exception.SdkServiceException;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class AwsErrors {

    private static final int MAX_MESSAGE_LENGTH = 300;

    private AwsErrors() {
    }

    /**
     * Whether the same call may succeed later: AWS throttles the caller, has a problem of its own or did not answer.
     */
    public static boolean isTransient(Exception exception) {
        if (exception instanceof SdkServiceException sdkServiceException) {
            return sdkServiceException.isThrottlingException() ||
                RemoteCallRetry.isTransient(sdkServiceException.statusCode());
        }

        return exception instanceof SdkException || exception instanceof IOException;
    }

    public static String describe(Exception exception) {
        if (exception instanceof AwsServiceException awsServiceException &&
            awsServiceException.awsErrorDetails() != null) {

            AwsErrorDetails awsErrorDetails = awsServiceException.awsErrorDetails();

            return "%s: %s (HTTP %d)".formatted(
                awsErrorDetails.errorCode(), truncate(awsErrorDetails.errorMessage()),
                awsServiceException.statusCode());
        }

        if (exception instanceof SdkException) {
            return "no response from AWS";
        }

        return String.valueOf(exception.getMessage());
    }

    private static String truncate(String message) {
        if (message == null) {
            return "no message";
        }

        return message.length() > MAX_MESSAGE_LENGTH ? message.substring(0, MAX_MESSAGE_LENGTH) + "..." : message;
    }
}
