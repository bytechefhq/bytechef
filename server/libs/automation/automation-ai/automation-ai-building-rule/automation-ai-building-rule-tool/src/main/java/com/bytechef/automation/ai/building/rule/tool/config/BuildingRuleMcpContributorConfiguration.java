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

package com.bytechef.automation.ai.building.rule.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.ai.building.rule.tool.ReadBuildingRuleTools;
import java.util.List;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class BuildingRuleMcpContributorConfiguration {

    private static final String INSTRUCTIONS = ToolInstructionsUtils.read("instructions_building_rules_mcp.txt");
    private static final String TOOL_NAME = "getBuildingRules";

    @Bean
    McpServerToolCallbackContributor buildingRuleMcpContributor(ReadBuildingRuleTools readBuildingRuleTools) {
        return new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(ToolCallbacks.from(readBuildingRuleTools));
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                return toolNames.contains(TOOL_NAME) ? List.of(INSTRUCTIONS) : List.of();
            }
        };
    }
}
