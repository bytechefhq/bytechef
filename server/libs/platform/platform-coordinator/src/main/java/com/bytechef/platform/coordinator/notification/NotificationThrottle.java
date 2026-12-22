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

package com.bytechef.platform.coordinator.notification;

import com.bytechef.tenant.util.TenantCacheKeyUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.Objects;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Lets one job failed email per notification and workflow through in each window and counts the ones it holds back. The
 * claim cache keeps an entry for one window, so whoever puts the entry first sends the email.
 *
 * @author Ivica Cardic
 */
public class NotificationThrottle {

    public static final String CLAIM_CACHE =
        "com.bytechef.platform.coordinator.notification.NotificationThrottle.claim";
    public static final String SUPPRESSED_COUNT_CACHE =
        "com.bytechef.platform.coordinator.notification.NotificationThrottle.suppressedCount";

    private final @Nullable CacheManager cacheManager;
    private final Duration window;

    /**
     * @param cacheManager keeps the claims; without it nothing is held back
     * @param window       the time between two emails; zero holds nothing back
     */
    @SuppressFBWarnings("EI")
    public NotificationThrottle(@Nullable CacheManager cacheManager, Duration window) {
        this.cacheManager = cacheManager;
        this.window = window;
    }

    /**
     * Claims the window for a notification of a workflow.
     *
     * @return the number of emails held back since the last one, or empty when this one must be held back too
     */
    public OptionalLong tryAcquire(long notificationId, @Nullable String workflowId) {
        if (cacheManager == null || !window.isPositive()) {
            return OptionalLong.of(0);
        }

        String key = getKey(notificationId, workflowId);

        Cache claimCache = getCache(cacheManager, CLAIM_CACHE);
        Cache suppressedCountCache = getCache(cacheManager, SUPPRESSED_COUNT_CACHE);

        Number suppressedCount = suppressedCountCache.get(key, Number.class);

        long count = suppressedCount == null ? 0 : suppressedCount.longValue();

        if (claimCache.putIfAbsent(key, true) == null) {
            suppressedCountCache.evict(key);

            return OptionalLong.of(count);
        }

        suppressedCountCache.put(key, count + 1);

        return OptionalLong.empty();
    }

    /**
     * Gives the window back when the email could not be sent, so the next failure sends one.
     */
    public void release(long notificationId, @Nullable String workflowId, long suppressedCount) {
        if (cacheManager == null || !window.isPositive()) {
            return;
        }

        String key = getKey(notificationId, workflowId);

        Cache claimCache = getCache(cacheManager, CLAIM_CACHE);
        Cache suppressedCountCache = getCache(cacheManager, SUPPRESSED_COUNT_CACHE);

        suppressedCountCache.put(key, suppressedCount + 1);
        claimCache.evict(key);
    }

    private static Cache getCache(CacheManager cacheManager, String name) {
        return Objects.requireNonNull(cacheManager.getCache(name), name);
    }

    private static String getKey(long notificationId, @Nullable String workflowId) {
        return TenantCacheKeyUtils.getKey(notificationId, workflowId);
    }
}
