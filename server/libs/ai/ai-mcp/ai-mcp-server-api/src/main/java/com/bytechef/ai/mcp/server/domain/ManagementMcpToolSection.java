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

import com.bytechef.platform.constant.PlatformType;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public enum ManagementMcpToolSection {

    PLATFORM("Platform", "Component catalog and docs that Automation and Embedded clients both use."),
    AUTOMATION("Automation", "Projects, workflows and everything else you build in Automation."),
    EMBEDDED("Embedded", "Integrations, connected users, Embedded MCP servers and their runs.");

    private final String description;
    private final String title;

    ManagementMcpToolSection(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public static ManagementMcpToolSection of(Set<PlatformType> platformTypes) {
        boolean automation = platformTypes.contains(PlatformType.AUTOMATION);
        boolean embedded = platformTypes.contains(PlatformType.EMBEDDED);

        if (automation && embedded) {
            return PLATFORM;
        }

        return embedded ? EMBEDDED : AUTOMATION;
    }

    public String getDescription() {
        return description;
    }

    public String getTitle() {
        return title;
    }

    public boolean isAlwaysOn() {
        return this == PLATFORM;
    }
}
