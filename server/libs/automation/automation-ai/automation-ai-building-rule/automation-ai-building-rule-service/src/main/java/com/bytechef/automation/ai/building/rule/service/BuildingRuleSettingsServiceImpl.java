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

package com.bytechef.automation.ai.building.rule.service;

import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class BuildingRuleSettingsServiceImpl implements BuildingRuleSettingsService {

    private static final String PROPERTY_KEY = "building_rule_settings";
    private static final String SUGGESTIONS_ENABLED = "suggestionsEnabled";

    private final PropertyService propertyService;

    @SuppressFBWarnings("EI")
    public BuildingRuleSettingsServiceImpl(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSuggestionsEnabled() {
        return propertyService.fetchProperty(PROPERTY_KEY, Property.Scope.PLATFORM, null)
            .map(Property::getValue)
            .map(value -> !Boolean.FALSE.equals(value.get(SUGGESTIONS_ENABLED)))
            .orElse(true);
    }

    @Override
    public void updateSuggestionsEnabled(boolean suggestionsEnabled) {
        propertyService.save(
            PROPERTY_KEY, Map.of(SUGGESTIONS_ENABLED, suggestionsEnabled), Property.Scope.PLATFORM, null);
    }
}
