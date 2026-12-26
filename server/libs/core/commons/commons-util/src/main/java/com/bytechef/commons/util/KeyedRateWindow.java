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

package com.bytechef.commons.util;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * @author Ivica Cardic
 */
public final class KeyedRateWindow<K> {

    private static final long WINDOW_MILLIS = 60_000;

    private final Clock clock;
    private final Cache<K, Window> windowCache;

    public KeyedRateWindow(Clock clock, long maxKeys) {
        this.clock = clock;
        this.windowCache = Caffeine.newBuilder()
            .executor(Runnable::run)
            .expireAfterWrite(Duration.ofMillis(WINDOW_MILLIS))
            .maximumSize(maxKeys)
            .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
            .build();
    }

    public long count(K key, long limitPerMinute) {
        ConcurrentMap<K, Window> windows = windowCache.asMap();

        Window window = windows.compute(
            key, (currentKey, currentWindow) -> nextWindow(currentWindow, clock.millis()));

        if (window.count() <= limitPerMinute) {
            return 0;
        }

        long remainingMillis = window.startMillis() + WINDOW_MILLIS - clock.millis();

        return Math.clamp(Math.ceilDiv(remainingMillis, 1000L), 1L, 60L);
    }

    public long keyCount() {
        windowCache.cleanUp();

        return windowCache.estimatedSize();
    }

    private static Window nextWindow(Window currentWindow, long nowMillis) {
        if (currentWindow == null) {
            return new Window(nowMillis, 1);
        }

        long elapsedMillis = nowMillis - currentWindow.startMillis();

        if (elapsedMillis < 0 || elapsedMillis >= WINDOW_MILLIS) {
            return new Window(nowMillis, 1);
        }

        return new Window(currentWindow.startMillis(), currentWindow.count() + 1);
    }

    private record Window(long startMillis, long count) {
    }
}
