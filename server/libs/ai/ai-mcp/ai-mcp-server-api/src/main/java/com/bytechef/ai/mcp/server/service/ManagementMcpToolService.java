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

package com.bytechef.ai.mcp.server.service;

import com.bytechef.ai.mcp.server.domain.ManagementMcpTool;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSettings;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * @author Ivica Cardic
 */
public interface ManagementMcpToolService {

    Set<String> getEnabledToolNames();

    ManagementMcpToolSettings getSettings();

    List<ManagementMcpTool> getTools();

    boolean isEnabled(ManagementMcpTool tool, ManagementMcpToolSettings settings);

    void updateSettings(UnaryOperator<ManagementMcpToolSettings> settingsUpdater);
}
