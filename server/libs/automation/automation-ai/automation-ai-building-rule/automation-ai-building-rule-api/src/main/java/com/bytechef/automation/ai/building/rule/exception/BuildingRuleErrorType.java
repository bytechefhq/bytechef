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

package com.bytechef.automation.ai.building.rule.exception;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.exception.AbstractErrorType;

/**
 * @author Ivica Cardic
 */
public class BuildingRuleErrorType extends AbstractErrorType {

    public static final BuildingRuleErrorType BUILDING_RULE_NOT_FOUND = new BuildingRuleErrorType(100);
    public static final BuildingRuleErrorType TEXT_REQUIRED = new BuildingRuleErrorType(101);
    public static final BuildingRuleErrorType TEXT_TOO_LONG = new BuildingRuleErrorType(102);
    public static final BuildingRuleErrorType TOO_MANY_BUILDING_RULES = new BuildingRuleErrorType(103);

    private BuildingRuleErrorType(int errorKey) {
        super(BuildingRule.class, errorKey);
    }
}
