/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.cache.SharedCaches;
import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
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
    void testSharesTheRunResumeAndLastTurnCachesWithTheirLocalTimeToLives() {
        SharedCaches sharedCaches = new AiHubCacheConfiguration().aiHubSharedCaches();

        assertThat(sharedCaches.cacheNames())
            .containsExactlyInAnyOrder(
                AiHubChatPresenceRegistry.CACHE_NAME,
                InFlightAiHubRunRegistry.CANCELLED_RUN_IDS_CACHE_NAME, InFlightAiHubRunRegistry.LEASES_CACHE_NAME,
                InFlightAiHubRunRegistry.PENDING_RUN_IDS_CACHE_NAME,
                InFlightAiHubRunRegistry.RETIRED_THREAD_IDS_CACHE_NAME, InFlightAiHubRunRegistry.RUN_ERRORS_CACHE_NAME,
                InFlightAiHubRunRegistry.STOPS_CACHE_NAME, WebhookResumeRegistry.CACHE_NAME,
                WorkflowChatGuard.LAST_TURN_CACHE_NAME);
        assertThat(sharedCaches.timeToLives()).isEqualTo(
            Map.of(
                AiHubChatPresenceRegistry.CACHE_NAME, Duration.ofSeconds(45),
                InFlightAiHubRunRegistry.CANCELLED_RUN_IDS_CACHE_NAME, Duration.ofMinutes(2),
                InFlightAiHubRunRegistry.LEASES_CACHE_NAME, Duration.ofSeconds(60),
                InFlightAiHubRunRegistry.PENDING_RUN_IDS_CACHE_NAME, Duration.ofMinutes(30),
                InFlightAiHubRunRegistry.RETIRED_THREAD_IDS_CACHE_NAME, Duration.ofMinutes(30),
                InFlightAiHubRunRegistry.RUN_ERRORS_CACHE_NAME, Duration.ofMinutes(10),
                InFlightAiHubRunRegistry.STOPS_CACHE_NAME, Duration.ofMinutes(2),
                WebhookResumeRegistry.CACHE_NAME, Duration.ofMinutes(30),
                WorkflowChatGuard.LAST_TURN_CACHE_NAME, Duration.ofMinutes(5)));
    }
}
