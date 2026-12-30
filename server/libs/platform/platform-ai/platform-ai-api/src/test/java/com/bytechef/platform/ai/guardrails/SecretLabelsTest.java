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

package com.bytechef.platform.ai.guardrails;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class SecretLabelsTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "[REDACTED_SECRET_1_0a1b2c3d]", "{\"request\":\"Use [REDACTED_SECRET_12_0a1b2c3d] now\"}",
        "[REDACTED\\_SECRET\\_1\\_0a1b2c3d]", "[REDACTED\\\\_SECRET\\\\_1\\\\_0a1b2c3d]",
        "%5BREDACTED%5FSECRET%5F1%5F0a1b2c3d%5D", "\\u005BREDACTED_SECRET_1_0a1b2c3d\\u005D"
    })
    void testNumberedLabelIsFound(String text) {
        assertThat(SecretLabels.contains(text)).isTrue();
    }

    @Test
    void testTextWithoutANumberedLabelIsNotTakenForOne() {
        assertThat(SecretLabels.contains("Explain what [REDACTED_SECRET] means")).isFalse();
        assertThat(SecretLabels.contains("REDACTED_SECRET_NAME")).isFalse();
    }
}
