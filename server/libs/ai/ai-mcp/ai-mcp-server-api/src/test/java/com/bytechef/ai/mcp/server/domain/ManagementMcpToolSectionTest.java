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

import com.bytechef.platform.constant.PlatformType;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ManagementMcpToolSectionTest {

    @Test
    void testOfDerivesTheSectionFromPlatformTypes() {
        assertThat(ManagementMcpToolSection.of(Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED)))
            .isEqualTo(ManagementMcpToolSection.PLATFORM);
        assertThat(ManagementMcpToolSection.of(Set.of(PlatformType.EMBEDDED)))
            .isEqualTo(ManagementMcpToolSection.EMBEDDED);
        assertThat(ManagementMcpToolSection.of(Set.of(PlatformType.AUTOMATION)))
            .isEqualTo(ManagementMcpToolSection.AUTOMATION);
        assertThat(ManagementMcpToolSection.of(Set.of())).isEqualTo(ManagementMcpToolSection.AUTOMATION);
    }

    @Test
    void testOnlyPlatformIsAlwaysOn() {
        assertThat(Arrays.stream(ManagementMcpToolSection.values())
            .map(ManagementMcpToolSection::getTitle)).containsExactly("Platform", "Automation", "Embedded");
        assertThat(ManagementMcpToolSection.PLATFORM.getDescription())
            .isEqualTo("Component catalog and docs that Automation and Embedded clients both use.");
        assertThat(ManagementMcpToolSection.AUTOMATION.getDescription())
            .isEqualTo("Projects, workflows and everything else you build in Automation.");
        assertThat(ManagementMcpToolSection.EMBEDDED.getDescription())
            .isEqualTo("Integrations, connected users, Embedded MCP servers and their runs.");

        for (ManagementMcpToolSection section : ManagementMcpToolSection.values()) {
            assertThat(section.isAlwaysOn())
                .as(section.name())
                .isEqualTo(section == ManagementMcpToolSection.PLATFORM);
        }
    }
}
