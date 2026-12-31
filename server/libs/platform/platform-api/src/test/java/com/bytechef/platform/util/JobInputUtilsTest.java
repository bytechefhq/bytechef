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

package com.bytechef.platform.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class JobInputUtilsTest {

    @Test
    void testCallerIsFoundAtAnyDepth() {
        assertThat(JobInputUtils.containsCaller("${__caller.id}")).isTrue();
        assertThat(JobInputUtils.containsCaller(Map.of("rows", List.of(Map.of("owner", "=__caller.login"))))).isTrue();
        assertThat(JobInputUtils.containsCaller(Map.of("${__caller.login}", 1))).isTrue();
    }

    @Test
    void testOtherValuesHaveNoCaller() {
        assertThat(JobInputUtils.containsCaller(null)).isFalse();
        assertThat(JobInputUtils.containsCaller(Map.of("owner", "ana@example.com", "count", 7))).isFalse();
    }
}
