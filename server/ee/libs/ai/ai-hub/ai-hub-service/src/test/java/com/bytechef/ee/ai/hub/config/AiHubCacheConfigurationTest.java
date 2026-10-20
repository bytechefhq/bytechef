/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.cache.SharedCaches;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubCacheConfigurationTest {

    @Test
    void testSharesTheResumeAndLastTurnCachesWithTheirLocalTimeToLives() {
        SharedCaches sharedCaches = new AiHubCacheConfiguration().aiHubSharedCaches();

        assertThat(sharedCaches.cacheNames())
            .containsExactlyInAnyOrder(WebhookResumeRegistry.CACHE_NAME, WorkflowChatGuard.LAST_TURN_CACHE_NAME);
        assertThat(sharedCaches.timeToLives()).isEqualTo(
            Map.of(
                WebhookResumeRegistry.CACHE_NAME, Duration.ofMinutes(30),
                WorkflowChatGuard.LAST_TURN_CACHE_NAME, Duration.ofMinutes(5)));
    }
}
