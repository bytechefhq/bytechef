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

package com.bytechef.platform.ai.guardrails;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.platform.constant.PlatformType;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class GuardrailsTargetTest {

    @Test
    void testNoContextAndAContextWithoutIdsAreUnresolved() {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.OTHER);

        GuardrailsTarget guardrailsTarget = GuardrailsTarget.of(builder.build());

        assertThat(guardrailsTarget.isUnresolved()).isTrue();

        guardrailsTarget = GuardrailsTarget.of(null);

        assertThat(guardrailsTarget.isUnresolved()).isTrue();
    }

    @Test
    void testAnyIdOrAnEmbeddedRunIsResolved() {
        assertThat(isUnresolved(builder().workspaceId(1L))).isFalse();
        assertThat(isUnresolved(builder().workflowId("workflow"))).isFalse();
        assertThat(isUnresolved(builder().connectedUserId(1L))).isFalse();
        assertThat(isUnresolved(builder().jobPrincipalId(1L))).isFalse();
        assertThat(isUnresolved(builder().platformType(PlatformType.EMBEDDED))).isFalse();
        assertThat(isUnresolved(builder().guardrailsRun(GuardrailsRun.ofInstallation()))).isFalse();
    }

    @Test
    void testAHelperForAnotherWorkspaceKeepsTheTargetOfTheChatAsItsParent() {
        AiUsageContext aiUsageContext = builder().workspaceId(1L)
            .workflowId("workflow")
            .build();

        GuardrailsTarget guardrailsTarget = GuardrailsTarget.of(aiUsageContext.inWorkspace(2L));

        assertThat(guardrailsTarget.workspaceId()).isEqualTo(2L);
        assertThat(guardrailsTarget.workflowId()).isNull();
        assertThat(guardrailsTarget.parent()).isEqualTo(GuardrailsTarget.of(aiUsageContext));
    }

    private static AiUsageContext.Builder builder() {
        return AiUsageContext.builder(AiUsageSource.AI_HUB);
    }

    private static boolean isUnresolved(AiUsageContext.Builder builder) {
        GuardrailsTarget guardrailsTarget = GuardrailsTarget.of(builder.build());

        return guardrailsTarget.isUnresolved();
    }
}
