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

package com.bytechef.ai.mcp.server.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ManagementMcpToolAreaTest {

    @Test
    void testOnlyCoreIsAlwaysOn() {
        for (ManagementMcpToolArea area : ManagementMcpToolArea.values()) {
            assertThat(area.isAlwaysOn())
                .as(area.name())
                .isEqualTo(area == ManagementMcpToolArea.CORE);
        }
    }

    @Test
    void testTitlesAndOrder() {
        assertThat(Arrays.stream(ManagementMcpToolArea.values())
            .map(ManagementMcpToolArea::getTitle))
                .containsExactly(
                    "Projects and workflows", "AI agents", "API Platform", "In-app apps", "Asset files", "Data tables",
                    "Knowledge bases", "Data syncs", "MCP and A2A servers", "Custom components");
    }
}
