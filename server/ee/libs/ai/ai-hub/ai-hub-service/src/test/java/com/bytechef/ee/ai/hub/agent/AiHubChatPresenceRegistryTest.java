/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry.Presence;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatPresenceRegistryTest {

    private static final long ANA_ID = 1L;
    private static final long BOB_ID = 2L;
    private static final String CLIENT_ID = "tab-1";
    private static final String THREAD_ID = "thread-1";

    private final Clock clock = mock(Clock.class);
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-29T10:00:00Z"));

    private AiHubChatPresenceRegistry aiHubChatPresenceRegistry;

    @BeforeEach
    void beforeEach() {
        when(clock.instant()).thenAnswer(invocation -> now.get());
        when(clock.millis()).thenAnswer(invocation -> now.get()
            .toEpochMilli());

        aiHubChatPresenceRegistry = new AiHubChatPresenceRegistry(new ConcurrentMapCacheManager(), clock);
    }

    @Test
    void testListsEverybodyWhoIsInTheChat() {
        aiHubChatPresenceRegistry.see(THREAD_ID, BOB_ID, CLIENT_ID, false);
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, true);
        aiHubChatPresenceRegistry.see("thread-2", 3L, CLIENT_ID, false);

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID))
            .containsExactly(new Presence(ANA_ID, true), new Presence(BOB_ID, false));
    }

    @Test
    void testLeavingRemovesOnlyThePersonWhoLeft() {
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, true);
        aiHubChatPresenceRegistry.see(THREAD_ID, BOB_ID, CLIENT_ID, false);

        aiHubChatPresenceRegistry.leave(THREAD_ID, ANA_ID, CLIENT_ID);

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(BOB_ID, false));
    }

    @Test
    void testAPersonStaysWhileAnotherOfTheirTabsIsOpen() {
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, "tab-1", false);
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, "tab-2", true);

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(ANA_ID, true));

        aiHubChatPresenceRegistry.leave(THREAD_ID, ANA_ID, "tab-2");

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(ANA_ID, false));

        aiHubChatPresenceRegistry.leave(THREAD_ID, ANA_ID, "tab-1");

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).isEmpty();
    }

    @Test
    void testLeavingAChatNobodyIsInStoresNothing() {
        ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(AiHubChatPresenceRegistry.CACHE_NAME);

        new AiHubChatPresenceRegistry(cacheManager, clock).leave(THREAD_ID, ANA_ID, CLIENT_ID);

        Cache cache = cacheManager.getCache(AiHubChatPresenceRegistry.CACHE_NAME);

        assertThat((Map<?, ?>) cache.getNativeCache()).isEmpty();
    }

    @Test
    void testAPersonWithoutAHeartbeatDisappearsWhileOthersStay() {
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, false);

        advance(Duration.ofSeconds(30));

        aiHubChatPresenceRegistry.see(THREAD_ID, BOB_ID, CLIENT_ID, false);

        advance(Duration.ofSeconds(15));

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(BOB_ID, false));
    }

    @Test
    void testTypingEndsBeforeThePresenceDoes() {
        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, true);

        advance(Duration.ofSeconds(5));

        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, false);

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(ANA_ID, true));

        advance(Duration.ofSeconds(5));

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID)).containsExactly(new Presence(ANA_ID, false));
    }

    @Test
    void testAHeartbeatArrivingAtTheSameTimeIsNotLost() {
        AtomicBoolean interleaved = new AtomicBoolean();

        ConcurrentMapCache cache = new ConcurrentMapCache(AiHubChatPresenceRegistry.CACHE_NAME) {

            @Override
            public ValueWrapper get(Object key) {
                ValueWrapper valueWrapper = super.get(key);

                if (interleaved.compareAndSet(false, true)) {
                    aiHubChatPresenceRegistry.see(THREAD_ID, BOB_ID, CLIENT_ID, false);
                }

                return valueWrapper;
            }
        };

        CacheManager cacheManager = mock(CacheManager.class);

        when(cacheManager.getCache(any())).thenReturn(cache);

        aiHubChatPresenceRegistry = new AiHubChatPresenceRegistry(cacheManager, clock);

        aiHubChatPresenceRegistry.see(THREAD_ID, ANA_ID, CLIENT_ID, false);

        assertThat(aiHubChatPresenceRegistry.getPresences(THREAD_ID))
            .containsExactly(new Presence(ANA_ID, false), new Presence(BOB_ID, false));
    }

    @Test
    void testTheContainerCreatesTheRegistry() {
        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            ConfigurableEnvironment environment = applicationContext.getEnvironment();

            MutablePropertySources propertySources = environment.getPropertySources();

            propertySources.addFirst(
                new MapPropertySource(
                    "test",
                    Map.of(
                        "bytechef.ai.copilot.enabled", "true", "bytechef.ai.hub.enabled", "true", "bytechef.edition",
                        "ee")));

            applicationContext.registerBean(CacheManager.class, () -> new ConcurrentMapCacheManager());
            applicationContext.registerBean(AiHubChatPresenceRegistry.class);

            applicationContext.refresh();

            assertThat(applicationContext.getBean(AiHubChatPresenceRegistry.class)).isNotNull();
        }
    }

    private void advance(Duration duration) {
        now.updateAndGet(instant -> instant.plus(duration));
    }
}
