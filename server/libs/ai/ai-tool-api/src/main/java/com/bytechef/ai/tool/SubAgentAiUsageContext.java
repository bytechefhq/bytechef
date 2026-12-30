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

import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import java.util.function.Supplier;

/**
 * @author Ivica Cardic
 */
public final class SubAgentAiUsageContext {

    private SubAgentAiUsageContext() {
    }

    public static <T> T callInInstallation(String toolName, Supplier<T> supplier) {
        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null) {
            return callWith(currentAiUsageContext, supplier);
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.agentId(toolName)
            .guardrailsRun(GuardrailsRun.ofInstallation())
            .build();

        return callWith(aiUsageContext, supplier);
    }

    public static <T> T callInWorkspace(String toolName, long workspaceId, Supplier<T> supplier) {
        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null) {
            return callWith(currentAiUsageContext.inWorkspace(workspaceId), supplier);
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.agentId(toolName)
            .workspaceId(workspaceId)
            .build();

        return callWith(aiUsageContext, supplier);
    }

    public static boolean isInAnotherWorkspace(long workspaceId) {
        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        return currentAiUsageContext != null && currentAiUsageContext.inWorkspace(workspaceId) != currentAiUsageContext;
    }

    private static <T> T callWith(AiUsageContext aiUsageContext, Supplier<T> supplier) {
        T result = AiUsageContextHolder.callWith(aiUsageContext, supplier);

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

        guardrailsRun.throwIfFailed();

        return result;
    }
}
