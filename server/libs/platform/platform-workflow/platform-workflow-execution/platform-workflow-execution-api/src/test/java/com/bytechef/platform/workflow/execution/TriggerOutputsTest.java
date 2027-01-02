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

package com.bytechef.platform.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.constant.JobInputConstants;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TriggerOutputsTest {

    @Test
    void testToJobInputsAddsTheRunOutputAndTheTriggerName() {
        Map<String, ?> jobInputs = TriggerOutputs.toJobInputs(
            Map.of("existingKey", "existingValue", "trigger1", "replaced"), "trigger1", "runOutput");

        assertThat(jobInputs).isEqualTo(
            Map.of(
                "existingKey", "existingValue", "trigger1", "runOutput", JobInputConstants.TRIGGER_NAME_INPUT,
                "trigger1"));
    }

    @Test
    void testToRunOutputsNullGivesOneEmptyMap() {
        assertThat(TriggerOutputs.toRunOutputs(false, null)).isEqualTo(List.of(Map.of()));
    }

    @Test
    void testToRunOutputsBatchNullGivesOneEmptyMap() {
        assertThat(TriggerOutputs.toRunOutputs(true, null)).isEqualTo(List.of(Map.of()));
    }

    @Test
    void testToRunOutputsListGivesItsItems() {
        assertThat(TriggerOutputs.toRunOutputs(false, List.of("first", "second")))
            .isEqualTo(List.of("first", "second"));
    }

    @Test
    void testToRunOutputsEmptyListGivesNothing() {
        assertThat(TriggerOutputs.toRunOutputs(false, List.of())).isEmpty();
    }

    @Test
    void testToRunOutputsSingleValueGivesItself() {
        assertThat(TriggerOutputs.toRunOutputs(false, "singleValue")).isEqualTo(List.of("singleValue"));
    }

    @Test
    void testToRunOutputsEmptyMapGivesItself() {
        assertThat(TriggerOutputs.toRunOutputs(false, Map.of())).isEqualTo(List.of(Map.of()));
    }

    @Test
    void testToRunOutputsBatchListGivesTheWholeList() {
        assertThat(TriggerOutputs.toRunOutputs(true, List.of("first", "second")))
            .isEqualTo(List.of(List.of("first", "second")));
    }

    @Test
    void testToRunOutputsBatchEmptyListGivesNothing() {
        assertThat(TriggerOutputs.toRunOutputs(true, List.of())).isEmpty();
    }

    @Test
    void testToRunOutputsBatchSingleValueGivesNothing() {
        assertThat(TriggerOutputs.toRunOutputs(true, "singleValue")).isEmpty();
    }
}
