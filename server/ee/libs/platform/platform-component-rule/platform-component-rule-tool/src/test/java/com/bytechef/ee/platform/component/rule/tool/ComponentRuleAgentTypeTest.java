/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleAgentTypeTest {

    @Test
    void testKeysAreUnique() {
        List<String> keys = Arrays.stream(ComponentRuleAgentType.values())
            .map(ComponentRuleAgentType::key)
            .toList();

        assertThat(keys).doesNotHaveDuplicates();
    }

    @Test
    void testNoComponentRuleAgentTypeIsAFallback() {
        assertThat(ComponentRuleAgentType.values()).noneMatch(ComponentRuleAgentType::isFallback);
    }
}
