/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.grpc;

import com.bytechef.ee.platform.component.remote.grpc.exception.ComponentDisabledErrorType;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ComponentDisabledErrors {

    private static final Metadata.Key<String> ERROR_KEY =
        Metadata.Key.of("component-disabled-error-key", Metadata.ASCII_STRING_MARSHALLER);

    private static final Metadata.Key<byte[]> MESSAGE_KEY =
        Metadata.Key.of("component-disabled-message-bin", Metadata.BINARY_BYTE_MARSHALLER);

    private ComponentDisabledErrors() {
    }

    public static Optional<ComponentDisabledException> fetchException(@Nullable Metadata trailers) {
        if (trailers == null) {
            return Optional.empty();
        }

        String errorKey = trailers.get(ERROR_KEY);
        byte[] message = trailers.get(MESSAGE_KEY);

        if (errorKey == null || message == null) {
            return Optional.empty();
        }

        return Optional.of(
            new ComponentDisabledException(
                new String(message, StandardCharsets.UTF_8),
                new ComponentDisabledErrorType(Integer.parseInt(errorKey))));
    }

    public static StatusRuntimeException toStatusException(ComponentDisabledException componentDisabledException) {
        String message = String.valueOf(componentDisabledException.getMessage());

        Metadata trailers = new Metadata();

        trailers.put(ERROR_KEY, String.valueOf(componentDisabledException.getErrorKey()));
        trailers.put(MESSAGE_KEY, message.getBytes(StandardCharsets.UTF_8));

        return Status.FAILED_PRECONDITION.withDescription(message)
            .withCause(componentDisabledException)
            .asRuntimeException(trailers);
    }
}
