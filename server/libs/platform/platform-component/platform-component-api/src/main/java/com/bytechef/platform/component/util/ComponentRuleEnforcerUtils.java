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

package com.bytechef.platform.component.util;

import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class ComponentRuleEnforcerUtils {

    public static final String BLOCKED = "blocked";
    public static final String REASON = "reason";

    private static final Logger log = LoggerFactory.getLogger(ComponentRuleEnforcerUtils.class);

    private ComponentRuleEnforcerUtils() {
    }

    public static Decision enforceBeforeCall(List<ComponentRuleEnforcer> componentRuleEnforcers, ToolCall toolCall) {
        for (ComponentRuleEnforcer componentRuleEnforcer : componentRuleEnforcers) {
            try {
                Decision decision = componentRuleEnforcer.enforceBeforeCall(toolCall);

                if (!(decision instanceof Decision.Allow)) {
                    return decision;
                }
            } catch (RuntimeException exception) {
                log.error(
                    "Could not evaluate component rules for tool '{}'; denying the call", toolCall.toolCallName(),
                    exception);

                return new Decision.Block(
                    "Tool '" + toolCall.toolCallName() +
                        "' was denied because its administrator rules could not be checked.");
            }
        }

        return new Decision.Allow();
    }

    public static Optional<Map<String, Object>> fetchNonSuspendableDenial(
        Decision decision, String approvalUnavailableReason) {

        if (decision instanceof Decision.Block block) {
            return Optional.of(toDenial(block.reason()));
        }

        if (decision instanceof Decision.RequireApproval requireApproval) {
            return Optional.of(
                toDenial(
                    "This tool call requires approval (" + requireApproval.title() + "), but " +
                        approvalUnavailableReason));
        }

        return Optional.empty();
    }

    public static void recordAfterCall(
        List<ComponentRuleEnforcer> componentRuleEnforcers, ToolCall toolCall, @Nullable Object output) {

        for (ComponentRuleEnforcer componentRuleEnforcer : componentRuleEnforcers) {
            try {
                componentRuleEnforcer.recordAfterCall(toolCall, output);
            } catch (RuntimeException exception) {
                log.warn("Could not record AFTER-phase rules for tool '{}'", toolCall.toolCallName(), exception);
            }
        }
    }

    public static void recordApprovalResolution(
        List<ComponentRuleEnforcer> componentRuleEnforcers, ToolCall toolCall, List<Long> ruleIds, boolean approved,
        @Nullable String approvedBy, @Nullable String rejectionReason) {

        for (ComponentRuleEnforcer componentRuleEnforcer : componentRuleEnforcers) {
            try {
                componentRuleEnforcer.recordApprovalResolution(
                    ruleIds, toolCall, approved, approvedBy, rejectionReason);
            } catch (RuntimeException exception) {
                log.warn("Could not record the approval resolution for rules {}", ruleIds, exception);
            }
        }
    }

    public static Map<String, Object> toDenial(String reason) {
        return Map.of(BLOCKED, true, REASON, reason);
    }
}
