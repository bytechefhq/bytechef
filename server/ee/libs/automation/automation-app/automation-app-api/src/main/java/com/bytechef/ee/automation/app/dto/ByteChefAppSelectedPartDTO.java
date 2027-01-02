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
public record ByteChefAppSelectedPartDTO(
    String sourceSha256, int line, String part, @Nullable String column, List<String> sourceLines) {

    public ByteChefAppSelectedPartDTO {
        sourceLines = List.copyOf(sourceLines);
    }
}
