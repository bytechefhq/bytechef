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

package com.bytechef.automation.ai.building.rule.agent;

import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleSettingsService;
import com.bytechef.automation.ai.building.rule.tool.ReadBuildingRuleTools;
import com.bytechef.automation.ai.building.rule.tool.SuggestBuildingRuleTools;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class BuildingRuleToolCallbacksImpl implements BuildingRuleToolCallbacks {

    private static final Logger log = LoggerFactory.getLogger(BuildingRuleToolCallbacksImpl.class);

    private final BuildingRuleSettingsService buildingRuleSettingsService;
    private final List<ToolCallback> readToolCallbacks;
    private final List<ToolCallback> suggestToolCallbacks;

    @SuppressFBWarnings("EI")
    public BuildingRuleToolCallbacksImpl(
        BuildingRuleSettingsService buildingRuleSettingsService, ReadBuildingRuleTools readBuildingRuleTools,
        SecurityContextRehydrator securityContextRehydrator, SuggestBuildingRuleTools suggestBuildingRuleTools) {

        this.buildingRuleSettingsService = buildingRuleSettingsService;
        this.readToolCallbacks = toToolCallbacks(readBuildingRuleTools, securityContextRehydrator);
        this.suggestToolCallbacks = toToolCallbacks(suggestBuildingRuleTools, securityContextRehydrator);
    }

    @Override
    public List<ToolCallback> getChatToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks);

        if (isSuggestionsEnabled()) {
            toolCallbacks.addAll(suggestToolCallbacks);
        }

        return toolCallbacks;
    }

    @Override
    public List<ToolCallback> getSubAgentToolCallbacks() {
        return List.copyOf(readToolCallbacks);
    }

    private boolean isSuggestionsEnabled() {
        try {
            return buildingRuleSettingsService.isSuggestionsEnabled();
        } catch (RuntimeException exception) {
            log.error("The building rule settings could not be read, suggestBuildingRule is not offered", exception);

            return false;
        }
    }

    private static List<ToolCallback> toToolCallbacks(
        Object tools, SecurityContextRehydrator securityContextRehydrator) {

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : ToolCallbacks.from(tools)) {
            toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return List.copyOf(toolCallbacks);
    }
}
