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

package com.bytechef.platform.ai.usage;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record AiUsageEvent(
    AiUsageContext context, @Nullable String provider, @Nullable String model, @Nullable String responseModel,
    @Nullable Long inputTokens, @Nullable Long outputTokens, @Nullable Long cacheReadTokens,
    @Nullable Long cacheWriteTokens, long durationMs, Instant createdDate) {

    static AiUsageEvent of(
        AiUsageContext context, @Nullable String provider, @Nullable String model, AiUsageTokens tokens,
        long durationMs) {

        return new AiUsageEvent(
            context, provider, model, tokens.getModel(), tokens.getInputTokens(provider), tokens.getOutputTokens(),
            tokens.getCacheReadTokens(), tokens.getCacheWriteTokens(), durationMs, Instant.now());
    }
}
