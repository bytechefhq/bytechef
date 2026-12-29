/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.cache.CompareAndSetCaches;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.Cache.ValueWrapper;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatPresenceRegistry {

    public static final String CACHE_NAME = "com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry.presence";
    public static final Duration PRESENCE_TTL = Duration.ofSeconds(45);

    static final Duration TYPING_TTL = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(AiHubChatPresenceRegistry.class);

    private static final int MAX_UPDATE_ATTEMPTS = 5;
    private static final String SEEN_AT_KEY_PREFIX = "seenAt:";
    private static final String TYPED_AT_KEY_PREFIX = "typedAt:";

    private final CacheManager cacheManager;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatPresenceRegistry(CacheManager cacheManager) {
        this(cacheManager, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    AiHubChatPresenceRegistry(CacheManager cacheManager, Clock clock) {
        this.cacheManager = cacheManager;
        this.clock = clock;
    }

    public List<Presence> getPresences(String threadId) {
        ValueWrapper valueWrapper = getCache().get(TenantCacheKeyUtils.getKey(threadId));

        Map<String, String> timestamps = toTimestamps(valueWrapper == null ? null : valueWrapper.get());

        Map<Long, Boolean> typingByUserId = new TreeMap<>();

        for (String key : timestamps.keySet()) {
            if (key.startsWith(SEEN_AT_KEY_PREFIX)) {
                String clientKey = key.substring(SEEN_AT_KEY_PREFIX.length());

                Long userId = Long.valueOf(clientKey.substring(0, clientKey.indexOf(':')));

                typingByUserId.merge(
                    userId, isWithin(timestamps.get(TYPED_AT_KEY_PREFIX + clientKey), TYPING_TTL), Boolean::logicalOr);
            }
        }

        return typingByUserId.entrySet()
            .stream()
            .map(entry -> new Presence(entry.getKey(), entry.getValue()))
            .toList();
    }

    public void leave(String threadId, long userId, String clientId) {
        String clientKey = userId + ":" + clientId;

        update(threadId, timestamps -> {
            timestamps.remove(SEEN_AT_KEY_PREFIX + clientKey);
            timestamps.remove(TYPED_AT_KEY_PREFIX + clientKey);
        });
    }

    public void see(String threadId, long userId, String clientId, boolean typing) {
        String clientKey = userId + ":" + clientId;
        String now = String.valueOf(clock.millis());

        update(threadId, timestamps -> {
            timestamps.put(SEEN_AT_KEY_PREFIX + clientKey, now);

            if (typing) {
                timestamps.put(TYPED_AT_KEY_PREFIX + clientKey, now);
            }
        });
    }

    private void update(String threadId, Consumer<Map<String, String>> timestampsConsumer) {
        Cache cache = getCache();
        String key = TenantCacheKeyUtils.getKey(threadId);

        for (int attempt = 0; attempt < MAX_UPDATE_ATTEMPTS; attempt++) {
            ValueWrapper valueWrapper = cache.get(key);

            Object previousValue = valueWrapper == null ? null : valueWrapper.get();

            Map<String, String> timestamps = toTimestamps(previousValue);

            timestampsConsumer.accept(timestamps);

            if (previousValue == null && timestamps.isEmpty()) {
                return;
            }

            boolean updated = previousValue == null
                ? cache.putIfAbsent(key, timestamps) == null
                : CompareAndSetCaches.replace(cache, key, previousValue, timestamps);

            if (updated) {
                return;
            }
        }

        log.debug("The presence of threadId={} was not updated, other updates kept winning", threadId);
    }

    private Map<String, String> toTimestamps(@Nullable Object value) {
        Map<String, String> timestamps = new TreeMap<>();

        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String timestamp = String.valueOf(entry.getValue());

                if (isWithin(timestamp, PRESENCE_TTL)) {
                    timestamps.put(String.valueOf(entry.getKey()), timestamp);
                }
            }
        }

        return timestamps;
    }

    private boolean isWithin(@Nullable String timestamp, Duration duration) {
        if (timestamp == null) {
            return false;
        }

        Instant expiresAt = Instant.ofEpochMilli(Long.parseLong(timestamp))
            .plus(duration);

        return clock.instant()
            .isBefore(expiresAt);
    }

    private Cache getCache() {
        return Objects.requireNonNull(cacheManager.getCache(CACHE_NAME), "cache " + CACHE_NAME);
    }

    public record Presence(long userId, boolean typing) {
    }
}
