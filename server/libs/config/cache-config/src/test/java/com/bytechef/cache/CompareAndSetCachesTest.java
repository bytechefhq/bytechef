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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.support.NoOpCache;

/**
 * @author Ivica Cardic
 */
class CompareAndSetCachesTest {

    @Test
    void testReplaceWritesOnlyWhenTheCurrentValueMatches() {
        for (Cache cache : localCaches()) {
            cache.put("lease", Map.of("leaseId", "first"));

            assertThat(CompareAndSetCaches.replace(cache, "lease", Map.of("leaseId", "other"), Map.of("leaseId", "x")))
                .isFalse();
            assertThat(cache.get("lease", Map.class)).isEqualTo(Map.of("leaseId", "first"));

            assertThat(
                CompareAndSetCaches.replace(cache, "lease", Map.of("leaseId", "first"), Map.of("leaseId", "second")))
                    .isTrue();
            assertThat(cache.get("lease", Map.class)).isEqualTo(Map.of("leaseId", "second"));
        }
    }

    @Test
    void testReplaceOfAnAbsentKeyWritesNothing() {
        for (Cache cache : localCaches()) {
            assertThat(CompareAndSetCaches.replace(cache, "lease", "first", "second")).isFalse();
            assertThat(cache.get("lease")).isNull();
        }
    }

    @Test
    void testEvictRemovesOnlyWhenTheCurrentValueMatches() {
        for (Cache cache : localCaches()) {
            cache.put("stop", "lease-1");

            assertThat(CompareAndSetCaches.evict(cache, "stop", "lease-2")).isFalse();
            assertThat(cache.get("stop", String.class)).isEqualTo("lease-1");

            assertThat(CompareAndSetCaches.evict(cache, "stop", "lease-1")).isTrue();
            assertThat(cache.get("stop")).isNull();
        }
    }

    @Test
    void testACompareAndSetCacheIsUsedDirectly() {
        RecordingCompareAndSetCache cache = new RecordingCompareAndSetCache();

        assertThat(CompareAndSetCaches.replace(cache, "key", "expected", "value")).isTrue();
        assertThat(CompareAndSetCaches.evict(cache, "key", "expected")).isTrue();
        assertThat(cache.calls).containsExactly("replace key expected value", "evict key expected");
    }

    @Test
    void testACacheWithoutAnAtomicNativeMapIsRefused() {
        NoOpCache cache = new NoOpCache("noOp");

        assertThatThrownBy(() -> CompareAndSetCaches.replace(cache, "key", "expected", "value"))
            .isInstanceOf(UnsupportedOperationException.class)
            .hasMessageContaining("noOp");
    }

    private static List<Cache> localCaches() {
        return List.of(
            new ConcurrentMapCache("concurrentMap"),
            new CaffeineCache(
                "caffeine", Caffeine.newBuilder()
                    .build()));
    }

    private static final class RecordingCompareAndSetCache extends ConcurrentMapCache implements CompareAndSetCache {

        private final List<String> calls = new ArrayList<>();

        private RecordingCompareAndSetCache() {
            super("recording");
        }

        @Override
        public boolean evict(Object key, Object expectedValue) {
            calls.add("evict " + key + " " + expectedValue);

            return true;
        }

        @Override
        public boolean replace(Object key, Object expectedValue, Object value) {
            calls.add("replace " + key + " " + expectedValue + " " + value);

            return true;
        }
    }
}
