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

package com.bytechef.ai.tool;

import com.bytechef.platform.ai.guardrails.GuardrailsRun;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import java.util.function.Supplier;

/**
 * @author Ivica Cardic
 */
public final class SubAgentAiUsageContext {

    private SubAgentAiUsageContext() {
    }

    public static <T> T callInInstallation(String toolName, Supplier<T> supplier) {
        if (AiUsageContextHolder.fetchCurrent() != null) {
            return supplier.get();
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.agentId(toolName)
            .guardrailsRun(GuardrailsRun.ofInstallation())
            .build();

        return AiUsageContextHolder.callWith(aiUsageContext, supplier);
    }

    public static <T> T callInWorkspace(String toolName, long workspaceId, Supplier<T> supplier) {
        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null) {
            return AiUsageContextHolder.callWith(currentAiUsageContext.inWorkspace(workspaceId), supplier);
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.agentId(toolName)
            .workspaceId(workspaceId)
            .build();

        return AiUsageContextHolder.callWith(aiUsageContext, supplier);
    }
}
