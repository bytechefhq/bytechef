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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class PlanLimitsTest {

    @Test
    void testUnlimitedHasNoLimits() {
        assertThat(PlanLimits.UNLIMITED.apiRequestsPerMinute()).isNull();
        assertThat(PlanLimits.UNLIMITED.asyncRequestsPerMinute()).isNull();
        assertThat(PlanLimits.UNLIMITED.connectedUserRequestsPerMinute()).isNull();
        assertThat(PlanLimits.UNLIMITED.maxConcurrentExecutions()).isNull();
        assertThat(PlanLimits.UNLIMITED.syncRequestsPerMinute()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, -1
    })
    void testRejectsValuesBelowOne(int value) {
        assertThatThrownBy(() -> new PlanLimits(value, null, null, null, null, 1, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("apiRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, value, null, null, null, 1, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("asyncRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, null, value, null, null, 1, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("connectedUserRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, null, null, value, null, 1, Duration.ofHours(25)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("maxConcurrentExecutions must be at least 1");
        assertThatThrownBy(() -> new PlanLimits(null, null, null, null, value, 1, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("syncRequestsPerMinute");
        assertThatThrownBy(() -> new PlanLimits(null, null, null, null, null, value, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("burstMultiplier");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "PT0S", "PT-1H"
    })
    void testMaxConcurrentExecutionsNeedsAPositiveStaleExecutionAfter(Duration staleExecutionAfter) {
        assertThatThrownBy(() -> new PlanLimits(null, null, null, 1, null, 1, staleExecutionAfter))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("staleExecutionAfter");

        assertThatCode(() -> new PlanLimits(null, null, null, null, null, 1, staleExecutionAfter))
            .doesNotThrowAnyException();
    }
}
