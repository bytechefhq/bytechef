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

import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

/**
 * @author Ivica Cardic
 */
class AiUsageTokens {

    private static final Logger log = LoggerFactory.getLogger(AiUsageTokens.class);

    private static final Set<String> CACHE_EXCLUDED_PROVIDERS = Set.of("amazonBedrock", "anthropic");

    private @Nullable Long cacheReadTokens;
    private @Nullable Long cacheWriteTokens;
    private @Nullable String model;
    private @Nullable Long outputTokens;
    private @Nullable Long promptTokens;
    private boolean responseReceived;

    void add(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null) {
            return;
        }

        responseReceived = true;

        try {
            addMetadata(chatResponse);
        } catch (RuntimeException exception) {
            log.error("Could not read the AI usage of a chat response", exception);
        }
    }

    private void addMetadata(ChatResponse chatResponse) {
        ChatResponseMetadata chatResponseMetadata = chatResponse.getMetadata();

        String responseModel = chatResponseMetadata.getModel();

        if (responseModel != null && !responseModel.isBlank()) {
            model = responseModel;
        }

        Usage usage = chatResponseMetadata.getUsage();

        if (usage == null || usage instanceof EmptyUsage) {
            return;
        }

        promptTokens = max(promptTokens, toLong(usage.getPromptTokens()));
        outputTokens = max(outputTokens, toLong(usage.getCompletionTokens()));
        cacheReadTokens = max(cacheReadTokens, usage.getCacheReadInputTokens());
        cacheWriteTokens = max(cacheWriteTokens, usage.getCacheWriteInputTokens());
    }

    @Nullable
    Long getCacheReadTokens() {
        return isReported() ? cacheReadTokens : null;
    }

    @Nullable
    Long getCacheWriteTokens() {
        return isReported() ? cacheWriteTokens : null;
    }

    @Nullable
    Long getInputTokens(@Nullable String provider) {
        if (!isReported()) {
            return null;
        }

        long inputTokens = orZero(promptTokens);

        if (provider != null && CACHE_EXCLUDED_PROVIDERS.contains(provider)) {
            inputTokens += orZero(cacheReadTokens) + orZero(cacheWriteTokens);
        }

        return inputTokens;
    }

    @Nullable
    String getModel() {
        return model;
    }

    @Nullable
    Long getOutputTokens() {
        return isReported() ? orZero(outputTokens) : null;
    }

    boolean isResponseReceived() {
        return responseReceived;
    }

    private boolean isReported() {
        return orZero(promptTokens) + orZero(outputTokens) + orZero(cacheReadTokens) + orZero(cacheWriteTokens) > 0;
    }

    private static @Nullable Long max(@Nullable Long first, @Nullable Long second) {
        if (first == null) {
            return second;
        }

        return second == null ? first : Long.valueOf(Math.max(first, second));
    }

    private static long orZero(@Nullable Long value) {
        return value == null ? 0 : value;
    }

    private static @Nullable Long toLong(@Nullable Integer value) {
        return value == null ? null : Long.valueOf(value);
    }
}
