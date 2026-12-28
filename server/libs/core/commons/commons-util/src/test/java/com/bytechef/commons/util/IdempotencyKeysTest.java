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

package com.bytechef.commons.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class IdempotencyKeysTest {

    private static final String SEED = "3f0c7a1e-1111-4222-8333-444455556666";

    @BeforeAll
    static void beforeAll() {
        JsonUtils.setObjectMapper(
            JsonMapper.builder()
                .build());
    }

    @Test
    void testStepIsStableAndHas32HexCharacters() {
        assertThat(IdempotencyKeys.step(SEED, "task_1", 0))
            .isEqualTo(IdempotencyKeys.step(SEED, "task_1", 0))
            .matches("[0-9a-f]{32}");
    }

    @Test
    void testStepSeparatesItsParts() {
        assertThat(
            Stream.of(
                IdempotencyKeys.step(SEED, "a", 1), IdempotencyKeys.step(SEED, "a", 11),
                IdempotencyKeys.step(SEED, "a1", 1), IdempotencyKeys.step(SEED, null, 1),
                IdempotencyKeys.step(SEED, "", 1), IdempotencyKeys.step(SEED, "a", 1, 0),
                IdempotencyKeys.step(SEED, "a", 1, "0"), IdempotencyKeys.step(SEED, "a", 1, (Object) null),
                IdempotencyKeys.step(SEED, "a", 1, 0, "x"), IdempotencyKeys.step(SEED, "a", 1, 1, "x"),
                IdempotencyKeys.step(SEED, "a", 1, 0, List.of("ab", "c")),
                IdempotencyKeys.step(SEED, "a", 1, 0, List.of("a", "bc")),
                IdempotencyKeys.subflowSeed(IdempotencyKeys.step(SEED, "a", 1)),
                IdempotencyKeys.operation(IdempotencyKeys.step(SEED, "a", 1), "a"),
                IdempotencyKeys.step(SEED, "a", 1, Map.of("id", 1)),
                IdempotencyKeys.step(SEED, "a", 1, Map.of("id", 2)),
                IdempotencyKeys.step(SEED, "a", 1, true), IdempotencyKeys.step(SEED, "a", 1, "true")))
                    .doesNotHaveDuplicates();
    }

    @Test
    void testStepSeparatesUnpairedSurrogatesFromQuestionMarks() {
        assertThat(
            Stream.of(
                IdempotencyKeys.step(SEED, "\uD800", 1), IdempotencyKeys.step(SEED, "\uDC00", 1),
                IdempotencyKeys.step(SEED, "?", 1)))
                    .doesNotHaveDuplicates();
    }

    @Test
    void testStepKeyDoesNotChange() {
        Map<String, Object> item = new LinkedHashMap<>();

        item.put("items", List.of("a", 1, true));
        item.put("note", null);

        assertThat(IdempotencyKeys.step(SEED, "loop_1", 2, 0, item))
            .isEqualTo("0599f96c2f099dd587b38682411253fd");
    }

    @Test
    void testStepIgnoresTheOrderOfObjectKeysAndTheNumberType() {
        Map<String, Object> first = new LinkedHashMap<>();

        first.put("id", 1);
        first.put("name", "Ana");

        Map<String, Object> second = new LinkedHashMap<>();

        second.put("name", "Ana");
        second.put("id", 1L);

        assertThat(IdempotencyKeys.step(SEED, "a", 1, 0, first))
            .isEqualTo(IdempotencyKeys.step(SEED, "a", 1, 0, second));
    }

    @Test
    void testStepReadsADateLikeItsJsonValue() {
        LocalDateTime dateTime = LocalDateTime.of(2026, 1, 1, 10, 0);

        assertThat(IdempotencyKeys.step(SEED, "a", 1, dateTime))
            .isEqualTo(IdempotencyKeys.step(SEED, "a", 1, JsonUtils.read(JsonUtils.write(dateTime))));
    }

    @Test
    void testNoParentKeyGivesNoKey() {
        assertThat(IdempotencyKeys.step(null, "a", 1)).isNull();
        assertThat(IdempotencyKeys.subflowSeed(null)).isNull();
    }

    @Test
    void testRandomKeysDiffer() {
        assertThat(IdempotencyKeys.random())
            .matches("[0-9a-f]{32}")
            .isNotEqualTo(IdempotencyKeys.random());
    }

    @Test
    void testNewSeedsDiffer() {
        assertThat(IdempotencyKeys.newSeed()).isNotEqualTo(IdempotencyKeys.newSeed());
    }

    @Test
    void testBlankOperationIsRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> IdempotencyKeys.operation("key", " "));
    }
}
