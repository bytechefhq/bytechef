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
record Presentation(@Nullable String title, @Nullable List<@Nullable Slide> slides) {

    record Slide(@Nullable String title, @Nullable List<@Nullable String> bullets) {
    }
}
