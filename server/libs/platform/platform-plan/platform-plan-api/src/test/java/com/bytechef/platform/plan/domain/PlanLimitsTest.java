/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.plan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class PlanLimitsTest {

    @Test
    void testUnlimitedHasNoLimits() {
        assertThat(PlanLimits.UNLIMITED.apiRequestsPerMinute()).isNull();
        assertThat(PlanLimits.UNLIMITED.syncRequestsPerMinute()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, -1
    })
    void testRejectsValuesBelowOne(int value) {
        assertThatThrownBy(() -> new PlanLimits(value, null, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("apiRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, value, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("syncRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, null, value))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("burstMultiplier");
    }
}
