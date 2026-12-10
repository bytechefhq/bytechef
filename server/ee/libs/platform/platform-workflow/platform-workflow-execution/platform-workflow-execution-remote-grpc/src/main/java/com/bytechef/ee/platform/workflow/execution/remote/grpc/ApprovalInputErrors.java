/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.grpc;

import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Carries the errors of an {@link ApprovalInputException} in the trailers of the failed call, so that the caller can
 * show the person who approves which form inputs are missing.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ApprovalInputErrors {

    private static final Metadata.Key<byte[]> APPROVAL_INPUT_ERROR_KEY =
        Metadata.Key.of("approval-input-error-bin", Metadata.BINARY_BYTE_MARSHALLER);

    private ApprovalInputErrors() {
    }

    public static Optional<ApprovalInputException> fetchException(@Nullable Metadata trailers) {
        if (trailers == null) {
            return Optional.empty();
        }

        Iterable<byte[]> values = trailers.getAll(APPROVAL_INPUT_ERROR_KEY);

        if (values == null) {
            return Optional.empty();
        }

        List<String> errors = new ArrayList<>();

        for (byte[] value : values) {
            errors.add(new String(value, StandardCharsets.UTF_8));
        }

        return Optional.of(new ApprovalInputException(errors));
    }

    public static StatusRuntimeException toStatusException(ApprovalInputException approvalInputException) {
        Metadata trailers = new Metadata();

        for (String error : approvalInputException.getErrors()) {
            trailers.put(APPROVAL_INPUT_ERROR_KEY, error.getBytes(StandardCharsets.UTF_8));
        }

        return Status.INVALID_ARGUMENT.withDescription(approvalInputException.getMessage())
            .withCause(approvalInputException)
            .asRuntimeException(trailers);
    }
}
