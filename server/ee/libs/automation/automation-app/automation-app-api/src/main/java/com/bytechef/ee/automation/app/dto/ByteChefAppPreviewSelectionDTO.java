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
public record ByteChefAppPreviewSelectionDTO(
    String sha256, int line, List<String> names, List<String> parents, @Nullable String column) {

    public ByteChefAppPreviewSelectionDTO {
        names = List.copyOf(names);
        parents = List.copyOf(parents);
    }
}
