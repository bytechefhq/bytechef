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

package com.bytechef.ai.mcp.server.configuration.facade;

import com.bytechef.ai.mcp.server.configuration.dto.ManagementMcpToolSectionDTO;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public interface ManagementMcpServerFacade {

    String getManagementMcpServerCanonicalUrl();

    String getManagementMcpServerUrl();

    List<ManagementMcpToolSectionDTO> getManagementMcpToolSections();

    String updateManagementMcpServerUrl();

    void updateManagementMcpToolAreaEnabled(ManagementMcpToolArea area, boolean enabled);

    void updateManagementMcpToolSectionEnabled(ManagementMcpToolSection section, boolean enabled);

    void updateManagementMcpToolEnabled(String toolName, boolean enabled);

}
