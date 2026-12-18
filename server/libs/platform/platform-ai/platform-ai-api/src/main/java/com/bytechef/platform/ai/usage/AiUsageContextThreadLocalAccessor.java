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

import io.micrometer.context.ThreadLocalAccessor;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class AiUsageContextThreadLocalAccessor implements ThreadLocalAccessor<AiUsageContext> {

    public static final String KEY = "bytechef.aiUsage";

    @Override
    public Object key() {
        return KEY;
    }

    @Override
    public @Nullable AiUsageContext getValue() {
        return AiUsageContextHolder.fetchCurrent();
    }

    @Override
    public void setValue(AiUsageContext aiUsageContext) {
        AiUsageContextHolder.set(aiUsageContext);
    }

    @Override
    public void setValue() {
        AiUsageContextHolder.clear();
    }
}
