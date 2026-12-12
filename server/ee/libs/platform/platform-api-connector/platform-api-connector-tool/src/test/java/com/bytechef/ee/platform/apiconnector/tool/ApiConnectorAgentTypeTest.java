/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorAgentTypeTest {

    @Test
    void testKeysAreUnique() {
        List<String> keys = Arrays.stream(ApiConnectorAgentType.values())
            .map(ApiConnectorAgentType::key)
            .toList();

        assertThat(keys).doesNotHaveDuplicates();
    }

    @Test
    void testNoApiConnectorAgentTypeIsAFallback() {
        assertThat(ApiConnectorAgentType.values()).noneMatch(ApiConnectorAgentType::isFallback);
    }
}
