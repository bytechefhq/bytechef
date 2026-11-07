/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentAgentTypeTest {

    @Test
    void testKeysAreUnique() {
        List<String> keys = Arrays.stream(CustomComponentAgentType.values())
            .map(CustomComponentAgentType::key)
            .toList();

        assertThat(keys).doesNotHaveDuplicates();
    }

    @Test
    void testNoCustomComponentAgentTypeIsAFallback() {
        assertThat(CustomComponentAgentType.values()).noneMatch(CustomComponentAgentType::isFallback);
    }
}
