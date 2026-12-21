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

package com.bytechef.platform.workflow.test.facade;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The paused editor test runs of this server, kept in memory until they are resumed, stopped, expire or are removed to
 * make room. A run removed by its expiry, by the cap or by {@link #discard(long)} is handed to the deleter, which
 * deletes its job; a run taken by {@link #remove(PausedTestRun)} is not, because its job goes on.
 *
 * @author Ivica Cardic
 */
final class PausedTestRuns {

    private final Cache<String, PausedTestRun> cache;
    private final Consumer<PausedTestRun> deleter;
    private final Object lock = new Object();
    private final int maximumSize;

    PausedTestRuns(
        int maximumSize, Duration expireAfterAccess, Scheduler scheduler, Ticker ticker,
        Consumer<PausedTestRun> deleter) {

        this.cache = Caffeine.newBuilder()
            .executor(Runnable::run)
            .expireAfterAccess(expireAfterAccess)
            .removalListener((@Nullable String key, @Nullable PausedTestRun pausedTestRun, RemovalCause cause) -> {
                if (cause.wasEvicted() && pausedTestRun != null) {
                    deleter.accept(pausedTestRun);
                }
            })
            .scheduler(scheduler)
            .ticker(ticker)
            .build();
        this.deleter = deleter;
        this.maximumSize = maximumSize;
    }

    void cleanUp() {
        cache.cleanUp();
    }

    boolean discard(long jobId) {
        PausedTestRun pausedTestRun = cache.asMap()
            .remove(TenantCacheKeyUtils.getKey(jobId));

        if (pausedTestRun == null) {
            return false;
        }

        deleter.accept(pausedTestRun);

        return true;
    }

    Optional<PausedTestRun> peek(long jobId) {
        return Optional.ofNullable(cache.getIfPresent(TenantCacheKeyUtils.getKey(jobId)));
    }

    void put(PausedTestRun pausedTestRun) {
        synchronized (lock) {
            cache.cleanUp();

            ConcurrentMap<String, PausedTestRun> pausedTestRunMap = cache.asMap();

            while (pausedTestRunMap.size() >= maximumSize) {
                Optional<Map.Entry<String, PausedTestRun>> oldestEntryOptional = pausedTestRunMap.entrySet()
                    .stream()
                    .min(Comparator.comparing(entry -> entry.getValue()
                        .pausedAt()));

                if (oldestEntryOptional.isEmpty()) {
                    break;
                }

                Map.Entry<String, PausedTestRun> oldestEntry = oldestEntryOptional.get();

                if (pausedTestRunMap.remove(oldestEntry.getKey(), oldestEntry.getValue())) {
                    deleter.accept(oldestEntry.getValue());
                }
            }

            cache.put(getKey(pausedTestRun), pausedTestRun);
        }
    }

    boolean remove(PausedTestRun pausedTestRun) {
        return cache.asMap()
            .remove(getKey(pausedTestRun), pausedTestRun);
    }

    private static String getKey(PausedTestRun pausedTestRun) {
        return TenantContext.callWithTenantId(
            pausedTestRun.tenantId(), () -> TenantCacheKeyUtils.getKey(pausedTestRun.jobId()));
    }

    /**
     * A paused run: its job, the tenant and the workflow it runs in, the user who started it, and when it paused.
     */
    record PausedTestRun(long jobId, String tenantId, String workflowId, @Nullable String userLogin, Instant pausedAt) {
    }
}
