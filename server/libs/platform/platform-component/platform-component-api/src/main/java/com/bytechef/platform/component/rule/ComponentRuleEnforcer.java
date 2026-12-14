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

package com.bytechef.platform.component.rule;

import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ComponentRuleEnforcer {

    String ANONYMOUS_REVIEWER = "ANONYMOUS_REVIEWER";
    String SELF_APPROVAL = "SELF_APPROVAL";

    @SuppressFBWarnings("EI")
    record ToolCall(
        String componentName, String toolName, String toolCallName, Map<String, ?> inputParameters,
        @Nullable Long connectionId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String approvedBy, @Nullable Long jobPrincipalId, @Nullable PlatformType platformType,
        @Nullable String workflowId, @Nullable Long workspaceId) {

        public ToolCall(
            String componentName, String toolName, String toolCallName, Map<String, ?> inputParameters,
            @Nullable Long connectionId, @Nullable Long jobId, @Nullable Long taskExecutionId,
            @Nullable String approvedBy, @Nullable Long jobPrincipalId, @Nullable PlatformType platformType) {

            this(
                componentName, toolName, toolCallName, inputParameters, connectionId, jobId, taskExecutionId,
                approvedBy, jobPrincipalId, platformType, null, null);
        }
    }

    record RuleMatch(long ruleId, String ruleAction, boolean strictFallback) {
    }

    sealed interface Decision permits Decision.Allow, Decision.Block, Decision.RequireApproval {

        List<RuleMatch> ruleMatches();

        @SuppressFBWarnings("EI")
        record Allow(List<RuleMatch> ruleMatches, boolean observed) implements Decision {

            public Allow() {
                this(List.of(), false);
            }
        }

        @SuppressFBWarnings("EI")
        record Block(String reason, List<RuleMatch> ruleMatches) implements Decision {

            public Block(String reason) {
                this(reason, List.of());
            }
        }

        @SuppressFBWarnings("EI")
        record RequireApproval(
            List<Long> ruleIds, String title, String description, Instant expiresAt, List<RuleMatch> ruleMatches,
            List<ApprovalChannel> approvalChannels, @Nullable Long approverWorkspaceId, @Nullable String triggeredBy)
            implements Decision {
        }
    }

    Decision enforceBeforeCall(ToolCall toolCall);

    List<RuleMatch> recordAfterCall(ToolCall toolCall, @Nullable Object output);

    void recordApprovalResolution(
        List<Long> ruleIds, ToolCall toolCall, boolean approved, @Nullable String approvedBy,
        @Nullable String rejectionReason);
}
