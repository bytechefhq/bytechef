/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record EmbeddedAutomationCodeWorkflowInfo(
    @JsonProperty("id") @JsonPropertyDescription("The ID of the Embedded automation") long id,
    @JsonProperty("name") @JsonPropertyDescription("The name of the Embedded automation") String name,
    @JsonProperty("language") @JsonPropertyDescription("The language of the code workflow, or null if it could not be resolved") @Nullable String language) {
}
