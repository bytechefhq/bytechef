/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class WebhookResumeRegistry {

    public static final String CACHE_NAME =
        "com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry.resumeUrls";

    private static final String JOB_ID_KEY = "jobId";
    private static final String RESUME_URL_KEY = "resumeUrl";

    private final CacheManager cacheManager;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WebhookResumeRegistry(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void register(String threadId, String resumeUrl) {
        register(threadId, resumeUrl, null);
    }

    public void register(String threadId, String resumeUrl, @Nullable Long jobId) {
        Map<String, Object> entry = new HashMap<>();

        entry.put(RESUME_URL_KEY, resumeUrl);

        if (jobId != null) {
            entry.put(JOB_ID_KEY, jobId);
        }

        getCache().put(threadId, entry);
    }

    public @Nullable String consume(String threadId) {
        PendingResume pendingResume = consumePending(threadId);

        return pendingResume == null ? null : pendingResume.resumeUrl();
    }

    public @Nullable PendingResume consumePending(String threadId) {
        Cache cache = getCache();

        Cache.ValueWrapper valueWrapper = cache.get(threadId);

        if (valueWrapper == null) {
            return null;
        }

        cache.evictIfPresent(threadId);

        return toPendingResume(valueWrapper.get());
    }

    public void clear(String threadId) {
        getCache().evictIfPresent(threadId);
    }

    private static @Nullable PendingResume toPendingResume(@Nullable Object value) {
        if (value instanceof String resumeUrl) {
            return new PendingResume(resumeUrl, null);
        }

        if (!(value instanceof Map<?, ?> entry) || !(entry.get(RESUME_URL_KEY) instanceof String resumeUrl)) {
            return null;
        }

        Long jobId = entry.get(JOB_ID_KEY) instanceof Number jobIdNumber ? jobIdNumber.longValue() : null;

        return new PendingResume(resumeUrl, jobId);
    }

    private Cache getCache() {
        Cache cache = cacheManager.getCache(CACHE_NAME);

        if (cache == null) {
            throw new IllegalStateException(
                "WebhookResumeRegistry cache '" + CACHE_NAME + "' is not configured. Add it to the CacheManager "
                    + "(Caffeine via registerCustomCache, Redis via withCacheConfiguration) so workflow-chat "
                    + "ask_user_question pause/resume can persist between turns.");
        }

        return cache;
    }

    public record PendingResume(String resumeUrl, @Nullable Long jobId) {
    }
}
