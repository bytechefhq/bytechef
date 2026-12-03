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
 * Per-chat resume URL registry, keyed by the chat's thread id. Workflow chats that emit {@code ask_user_question} pause
 * execution and hand the client a {@code resumeUrl} to POST the user's answer to. The URL is registered here on the way
 * through and consumed on the next user turn to decide whether to start a fresh workflow run (the default) or resume
 * the paused one.
 *
 * <p>
 * Backed by Spring's {@link CacheManager} so multi-instance deployments work correctly. The cache name
 * ({@value #CACHE_NAME}) is configured by the platform's central {@code CacheConfiguration}, which also sets the TTL.
 * </p>
 *
 * <p>
 * <b>TTL is correctness, not just hygiene.</b> A paused workflow that exceeds the cache TTL also likely exceeds the
 * workflow engine's server-side timeout, so a resume attempt after that boundary would fail anyway.
 * </p>
 *
 * <p>
 * <b>Keyed by thread id, not chat id.</b> The cache is shared by every tenant and entries are put directly, without the
 * tenant-aware key generator, so a numeric chat id would collide across schema-per-tenant tenants. Workflow chat thread
 * ids are random UUIDs.
 * </p>
 *
 * <p>
 * <b>consume() is not strictly atomic across instances.</b> Spring Cache exposes {@link Cache#get} and
 * {@link Cache#evictIfPresent} as separate operations. The worst case is a duplicate resume POST when two
 * near-simultaneous turns from the same chat hit two different instances and both observe the entry before either
 * evicts; that is narrow enough to accept.
 * </p>
 *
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
