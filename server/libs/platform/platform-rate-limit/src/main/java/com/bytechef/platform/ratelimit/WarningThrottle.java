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

package com.bytechef.platform.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.ConcurrentMap;

/**
 * @author Ivica Cardic
 */
class WarningThrottle {

    private static final int MAX_KEYS = 1_000;

    private final Cache<String, Boolean> recentWarnings = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(1))
        .maximumSize(MAX_KEYS)
        .build();

    boolean tryAcquire(String key) {
        ConcurrentMap<String, Boolean> recentWarningMap = recentWarnings.asMap();

        return recentWarningMap.putIfAbsent(key, Boolean.TRUE) == null;
    }
}
