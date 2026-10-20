/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WebhookResumeRegistryTest {

    @Test
    void testConsumeReturnsNullWhenNoEntry() {
        WebhookResumeRegistry registry = newRegistry();

        assertThat(registry.consume("thread-42")).isNull();
    }

    @Test
    void testRegisterThenConsumeReturnsUrl() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-42", "https://example.com/resume/abc");

        assertThat(registry.consume("thread-42")).isEqualTo("https://example.com/resume/abc");
    }

    @Test
    void testConsumeRemovesTheEntry() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-42", "https://example.com/resume/abc");

        assertThat(registry.consume("thread-42")).isEqualTo("https://example.com/resume/abc");
        assertThat(registry.consume("thread-42")).isNull();
    }

    @Test
    void testRegisterOverwritesPriorEntry() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-42", "https://example.com/resume/old");
        registry.register("thread-42", "https://example.com/resume/new");

        assertThat(registry.consume("thread-42")).isEqualTo("https://example.com/resume/new");
    }

    @Test
    void testRegistryIsKeyedByThreadId() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-1", "https://example.com/resume/one");
        registry.register("thread-2", "https://example.com/resume/two");

        assertThat(registry.consume("thread-1")).isEqualTo("https://example.com/resume/one");
        assertThat(registry.consume("thread-2")).isEqualTo("https://example.com/resume/two");
    }

    @Test
    void testChatsWithTheSameNumericIdInDifferentTenantsDoNotShareASlot() {
        WebhookResumeRegistry registry = newRegistry();
        AiHubChat tenantAChat = newChat(11L, "a1b2c3d4-0000-4000-8000-00000000000a");
        AiHubChat tenantBChat = newChat(11L, "a1b2c3d4-0000-4000-8000-00000000000b");

        registry.register(tenantAChat.getThreadId(), "https://tenant-a.example.com/resume");

        assertThat(registry.consume(tenantBChat.getThreadId())).isNull();
        assertThat(registry.consume(tenantAChat.getThreadId())).isEqualTo("https://tenant-a.example.com/resume");
    }

    @Test
    void testConsumePendingReturnsTheJobIdRegisteredWithTheUrl() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-7", "https://example.com/resume/seven", 70L);
        registry.register("thread-8", "https://example.com/resume/eight");

        assertThat(registry.consumePending("thread-7"))
            .isEqualTo(new WebhookResumeRegistry.PendingResume("https://example.com/resume/seven", 70L));
        assertThat(registry.consumePending("thread-8"))
            .isEqualTo(new WebhookResumeRegistry.PendingResume("https://example.com/resume/eight", null));
        assertThat(registry.consumePending("thread-7")).isNull();
    }

    @Test
    void testClearDropsThePendingResumeUrl() {
        WebhookResumeRegistry registry = newRegistry();

        registry.register("thread-5", "http://resume");
        registry.clear("thread-5");

        assertThat(registry.consume("thread-5")).isNull();
    }

    private static AiHubChat newChat(long chatId, String threadId) {
        AiHubChat chat = new AiHubChat(3L);

        chat.setId(chatId);
        chat.setThreadId(threadId);

        return chat;
    }

    private static WebhookResumeRegistry newRegistry() {
        ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME);

        return new WebhookResumeRegistry(cacheManager);
    }
}
