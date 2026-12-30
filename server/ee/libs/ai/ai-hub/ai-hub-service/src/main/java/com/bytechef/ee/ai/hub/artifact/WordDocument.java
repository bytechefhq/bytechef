/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record WordDocument(@Nullable String title, @Nullable List<@Nullable Section> sections) {

    record Section(@Nullable String heading, @Nullable List<@Nullable String> paragraphs) {
    }
}
