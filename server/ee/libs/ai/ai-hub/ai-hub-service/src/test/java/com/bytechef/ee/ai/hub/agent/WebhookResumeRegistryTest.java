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
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        assertThat(webhookResumeRegistry.consume("thread-42")).isNull();
    }

    @Test
    void testRegisterThenConsumeReturnsUrl() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-42", "https://example.com/resume/abc");

        assertThat(webhookResumeRegistry.consume("thread-42")).isEqualTo("https://example.com/resume/abc");
    }

    @Test
    void testConsumeRemovesTheEntry() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-42", "https://example.com/resume/abc");

        assertThat(webhookResumeRegistry.consume("thread-42")).isEqualTo("https://example.com/resume/abc");
        assertThat(webhookResumeRegistry.consume("thread-42")).isNull();
    }

    @Test
    void testRegisterOverwritesPriorEntry() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-42", "https://example.com/resume/old");
        webhookResumeRegistry.register("thread-42", "https://example.com/resume/new");

        assertThat(webhookResumeRegistry.consume("thread-42")).isEqualTo("https://example.com/resume/new");
    }

    @Test
    void testRegistryIsKeyedByThreadId() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-1", "https://example.com/resume/one");
        webhookResumeRegistry.register("thread-2", "https://example.com/resume/two");

        assertThat(webhookResumeRegistry.consume("thread-1")).isEqualTo("https://example.com/resume/one");
        assertThat(webhookResumeRegistry.consume("thread-2")).isEqualTo("https://example.com/resume/two");
    }

    @Test
    void testChatsWithTheSameNumericIdInDifferentTenantsDoNotShareASlot() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();
        AiHubChat tenantAChat = createChat(11L, "a1b2c3d4-0000-4000-8000-00000000000a");
        AiHubChat tenantBChat = createChat(11L, "a1b2c3d4-0000-4000-8000-00000000000b");

        webhookResumeRegistry.register(tenantAChat.getThreadId(), "https://tenant-a.example.com/resume");

        assertThat(webhookResumeRegistry.consume(tenantBChat.getThreadId())).isNull();
        assertThat(webhookResumeRegistry.consume(tenantAChat.getThreadId()))
            .isEqualTo("https://tenant-a.example.com/resume");
    }

    @Test
    void testConsumePendingReturnsTheJobIdRegisteredWithTheUrl() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-7", "https://example.com/resume/seven", 70L);
        webhookResumeRegistry.register("thread-8", "https://example.com/resume/eight");

        assertThat(webhookResumeRegistry.consumePending("thread-7"))
            .isEqualTo(new WebhookResumeRegistry.PendingResume("https://example.com/resume/seven", 70L));
        assertThat(webhookResumeRegistry.consumePending("thread-8"))
            .isEqualTo(new WebhookResumeRegistry.PendingResume("https://example.com/resume/eight", null));
        assertThat(webhookResumeRegistry.consumePending("thread-7")).isNull();
    }

    @Test
    void testClearDropsThePendingResumeUrl() {
        WebhookResumeRegistry webhookResumeRegistry = createRegistry();

        webhookResumeRegistry.register("thread-5", "http://resume");
        webhookResumeRegistry.clear("thread-5");

        assertThat(webhookResumeRegistry.consume("thread-5")).isNull();
    }

    private static AiHubChat createChat(long chatId, String threadId) {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(chatId);
        aiHubChat.setThreadId(threadId);

        return aiHubChat;
    }

    private static WebhookResumeRegistry createRegistry() {
        ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME);

        return new WebhookResumeRegistry(cacheManager);
    }
}
