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

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class AiUsageEventPublisher {

    private static final List<AiUsageEventListener> LISTENERS = new CopyOnWriteArrayList<>();

    private static final Logger log = LoggerFactory.getLogger(AiUsageEventPublisher.class);

    private AiUsageEventPublisher() {
    }

    public static void addListener(AiUsageEventListener aiUsageEventListener) {
        LISTENERS.add(aiUsageEventListener);
    }

    public static void removeListener(AiUsageEventListener aiUsageEventListener) {
        LISTENERS.remove(aiUsageEventListener);
    }

    public static void publish(AiUsageEvent aiUsageEvent) {
        for (AiUsageEventListener aiUsageEventListener : LISTENERS) {
            try {
                aiUsageEventListener.onAiUsageEvent(aiUsageEvent);
            } catch (RuntimeException exception) {
                log.error("Could not record the AI usage of provider {}", aiUsageEvent.provider(), exception);
            }
        }
    }

    static void publish(Supplier<AiUsageEvent> aiUsageEventSupplier) {
        if (LISTENERS.isEmpty()) {
            return;
        }

        AiUsageEvent aiUsageEvent;

        try {
            aiUsageEvent = aiUsageEventSupplier.get();
        } catch (RuntimeException exception) {
            log.error("Could not create the AI usage event", exception);

            return;
        }

        publish(aiUsageEvent);
    }

    public static void publishModelCall(@Nullable String model, long startNanos) {
        publish(() -> {
            AiUsageContext aiUsageContext = resolveContext(AiUsageContextHolder.fetchCurrent());

            return AiUsageEvent.of(
                aiUsageContext, aiUsageContext.resolveProvider(), model, new AiUsageTokens(),
                toDurationMs(startNanos));
        });
    }

    static AiUsageContext resolveContext(@Nullable AiUsageContext aiUsageContext) {
        if (aiUsageContext != null) {
            return aiUsageContext;
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.OTHER);

        return builder.build();
    }

    static long toDurationMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
