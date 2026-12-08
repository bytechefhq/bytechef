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

package com.bytechef.cache;

import java.util.concurrent.ConcurrentMap;
import org.springframework.cache.Cache;

/**
 * @author Ivica Cardic
 */
public final class CompareAndSetCaches {

    private CompareAndSetCaches() {
    }

    public static boolean evict(Cache cache, Object key, Object expectedValue) {
        if (cache instanceof CompareAndSetCache compareAndSetCache) {
            return compareAndSetCache.evict(key, expectedValue);
        }

        ConcurrentMap<Object, Object> nativeMap = getNativeMap(cache);

        return nativeMap.remove(key, expectedValue);
    }

    public static boolean replace(Cache cache, Object key, Object expectedValue, Object value) {
        if (cache instanceof CompareAndSetCache compareAndSetCache) {
            return compareAndSetCache.replace(key, expectedValue, value);
        }

        ConcurrentMap<Object, Object> nativeMap = getNativeMap(cache);

        return nativeMap.replace(key, expectedValue, value);
    }

    @SuppressWarnings("unchecked")
    private static ConcurrentMap<Object, Object> getNativeMap(Cache cache) {
        Object nativeCache = cache.getNativeCache();

        if (nativeCache instanceof com.github.benmanes.caffeine.cache.Cache<?, ?> caffeineCache) {
            return (ConcurrentMap<Object, Object>) caffeineCache.asMap();
        }

        if (nativeCache instanceof ConcurrentMap<?, ?> concurrentMap) {
            return (ConcurrentMap<Object, Object>) concurrentMap;
        }

        throw new UnsupportedOperationException("Cache " + cache.getName() + " does not support compare-and-set");
    }
}
