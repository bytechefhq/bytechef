/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ByteChefAppPreviewReportDTO(
    String sha256, State state, List<PreviewError> errors, boolean sampleData) {

    public ByteChefAppPreviewReportDTO {
        errors = List.copyOf(errors);
    }

    public ByteChefAppPreviewReportDTO(String sha256, State state, List<PreviewError> errors) {
        this(sha256, state, errors, false);
    }

    public enum Place {
        COMPILE, RUNTIME, RENDER, CALL, BUDGET
    }

    public enum State {
        RUNNING, FAILED, ENDED, ASKING
    }

    public record PreviewError(
        Place place, @Nullable String code, @Nullable Integer line, @Nullable Integer column,
        @Nullable String detail) {
    }
}
