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

package com.bytechef.ai.mcp.server.configuration.web.graphql;

import com.bytechef.ai.mcp.server.configuration.dto.ManagementMcpToolSectionDTO;
import com.bytechef.ai.mcp.server.configuration.facade.ManagementMcpServerFacade;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * GraphQL controller for managing MCP Server configuration. Delegates to {@link ManagementMcpServerFacade}, where the
 * tenant-admin authorization for the secret-exposing platform MCP URL lives.
 *
 * @author Ivica Cardic
 */
@Controller
class ManagementMcpServerGraphQlController {

    private final ManagementMcpServerFacade managementMcpServerFacade;

    @SuppressFBWarnings("EI")
    ManagementMcpServerGraphQlController(ManagementMcpServerFacade managementMcpServerFacade) {
        this.managementMcpServerFacade = managementMcpServerFacade;
    }

    @QueryMapping
    String managementMcpServerCanonicalUrl() {
        return managementMcpServerFacade.getManagementMcpServerCanonicalUrl();
    }

    @QueryMapping
    String managementMcpServerUrl() {
        return managementMcpServerFacade.getManagementMcpServerUrl();
    }

    @QueryMapping
    List<ManagementMcpToolSectionDTO> managementMcpToolSections() {
        return managementMcpServerFacade.getManagementMcpToolSections();
    }

    @MutationMapping
    String updateManagementMcpServerUrl() {
        return managementMcpServerFacade.updateManagementMcpServerUrl();
    }

    @MutationMapping
    boolean updateManagementMcpToolAreaEnabled(@Argument ManagementMcpToolArea area, @Argument boolean enabled) {
        managementMcpServerFacade.updateManagementMcpToolAreaEnabled(area, enabled);

        return true;
    }

    @MutationMapping
    boolean updateManagementMcpToolSectionEnabled(
        @Argument ManagementMcpToolSection section, @Argument boolean enabled) {

        managementMcpServerFacade.updateManagementMcpToolSectionEnabled(section, enabled);

        return true;
    }

    @MutationMapping
    boolean updateManagementMcpToolEnabled(@Argument String toolName, @Argument boolean enabled) {
        managementMcpServerFacade.updateManagementMcpToolEnabled(toolName, enabled);

        return true;
    }
}
