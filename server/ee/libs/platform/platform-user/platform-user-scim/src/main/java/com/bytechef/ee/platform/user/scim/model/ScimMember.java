/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/**
 * SCIM 2.0 Group member reference (RFC 7643 Section 4.2).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScimMember(
    @Nullable String value, @JsonProperty("$ref") @Nullable String ref, @Nullable String type,
    @Nullable String display) {
}
