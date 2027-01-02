/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConversationMessageStateTest {

    @Test
    void testStoredOrdinals() {
        assertThat(Arrays.stream(AppConversationMessageState.values())
            .map(Enum::name)
            .toList())
                .containsExactly("RUNNING", "COMPLETED", "STOPPED", "FAILED");
    }
}
