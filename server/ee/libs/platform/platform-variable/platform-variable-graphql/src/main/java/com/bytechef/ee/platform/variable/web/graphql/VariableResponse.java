/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.web.graphql;

import com.bytechef.ee.platform.variable.domain.Variable;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 */
public record VariableResponse(
    long id, String name, String value, long environmentId, @Nullable String createdBy, @Nullable String createdDate,
    @Nullable String lastModifiedBy, @Nullable String lastModifiedDate) {

    public static VariableResponse of(Variable variable) {
        Instant createdDate = variable.createdDate();
        Instant lastModifiedDate = variable.lastModifiedDate();

        return new VariableResponse(
            variable.id(), variable.name(), variable.value(), variable.environmentId(), variable.createdBy(),
            createdDate == null ? null : createdDate.toString(), variable.lastModifiedBy(),
            lastModifiedDate == null ? null : lastModifiedDate.toString());
    }
}
