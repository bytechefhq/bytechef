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

import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiUsageContextHolder {

    private static final ThreadLocal<AiUsageContext> CONTEXT = new ThreadLocal<>();

    private AiUsageContextHolder() {
    }

    public static <T> T callWith(AiUsageContext aiUsageContext, Supplier<T> supplier) {
        AiUsageContext previousAiUsageContext = CONTEXT.get();

        CONTEXT.set(aiUsageContext);

        try {
            return supplier.get();
        } finally {
            restore(previousAiUsageContext);
        }
    }

    public static <T> T callWithProvider(String provider, Supplier<T> supplier) {
        AiUsageContext aiUsageContext = AiUsageEventPublisher.resolveContext(CONTEXT.get());

        return callWith(aiUsageContext.withProvider(provider), supplier);
    }

    public static void clear() {
        CONTEXT.remove();
    }

    public static @Nullable AiUsageContext fetchCurrent() {
        return CONTEXT.get();
    }

    public static void restore(@Nullable AiUsageContext aiUsageContext) {
        if (aiUsageContext == null) {
            CONTEXT.remove();
        } else {
            CONTEXT.set(aiUsageContext);
        }
    }

    public static void runWith(AiUsageContext aiUsageContext, Runnable runnable) {
        AiUsageContext previousAiUsageContext = CONTEXT.get();

        CONTEXT.set(aiUsageContext);

        try {
            runnable.run();
        } finally {
            restore(previousAiUsageContext);
        }
    }

    public static void set(AiUsageContext aiUsageContext) {
        CONTEXT.set(aiUsageContext);
    }
}
