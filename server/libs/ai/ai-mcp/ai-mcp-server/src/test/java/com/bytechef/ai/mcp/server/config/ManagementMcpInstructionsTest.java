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

package com.bytechef.ai.mcp.server.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ManagementMcpInstructionsTest {

    @Test
    void testContributedInstructionsFollowTheOverviewAndPrecedeSearch() {
        String instructions = ManagementMcpInstructions.build(
            List.of("First contributed paragraph.", "Second contributed paragraph."));

        int first = instructions.indexOf("First contributed paragraph.");
        int second = instructions.indexOf("Second contributed paragraph.");

        assertThat(first).isGreaterThan(instructions.indexOf("ByteChef management server."));
        assertThat(second).isGreaterThan(first);
        assertThat(instructions.indexOf("To find something")).isGreaterThan(second);
    }

    @Test
    void testContainsNoEmDash() {
        assertThat(ManagementMcpInstructions.build(List.of())).doesNotContain("—");
    }
}
