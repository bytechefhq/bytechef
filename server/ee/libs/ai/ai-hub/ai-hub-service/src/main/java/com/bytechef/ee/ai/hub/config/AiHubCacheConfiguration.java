/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.cache.SharedCaches;
import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnAiHub
class AiHubCacheConfiguration {

    @Bean
    SharedCaches aiHubSharedCaches() {
        return SharedCaches.of(
            AiHubChatPresenceRegistry.CACHE_NAME, InFlightAiHubRunRegistry.CANCELLED_RUN_IDS_CACHE_NAME,
            InFlightAiHubRunRegistry.LEASES_CACHE_NAME,
            InFlightAiHubRunRegistry.PENDING_RUN_IDS_CACHE_NAME, InFlightAiHubRunRegistry.RETIRED_THREAD_IDS_CACHE_NAME,
            InFlightAiHubRunRegistry.RUN_ERRORS_CACHE_NAME, InFlightAiHubRunRegistry.STOPS_CACHE_NAME,
            WebhookResumeRegistry.CACHE_NAME, WorkflowChatGuard.LAST_TURN_CACHE_NAME)
            .withTimeToLive(AiHubChatPresenceRegistry.CACHE_NAME, AiHubChatPresenceRegistry.PRESENCE_TTL)
            .withTimeToLive(
                InFlightAiHubRunRegistry.CANCELLED_RUN_IDS_CACHE_NAME, InFlightAiHubRunRegistry.CANCELLED_RUN_ID_TTL)
            .withTimeToLive(InFlightAiHubRunRegistry.LEASES_CACHE_NAME, InFlightAiHubRunRegistry.LEASE_TTL)
            .withTimeToLive(InFlightAiHubRunRegistry.PENDING_RUN_IDS_CACHE_NAME, InFlightAiHubRunRegistry.ENTRY_TTL)
            .withTimeToLive(InFlightAiHubRunRegistry.RETIRED_THREAD_IDS_CACHE_NAME, InFlightAiHubRunRegistry.ENTRY_TTL)
            .withTimeToLive(InFlightAiHubRunRegistry.RUN_ERRORS_CACHE_NAME, InFlightAiHubRunRegistry.RUN_ERROR_TTL)
            .withTimeToLive(InFlightAiHubRunRegistry.STOPS_CACHE_NAME, InFlightAiHubRunRegistry.DRAIN_TIMEOUT)
            .withTimeToLive(WebhookResumeRegistry.CACHE_NAME, Duration.ofMinutes(30))
            .withTimeToLive(WorkflowChatGuard.LAST_TURN_CACHE_NAME, Duration.ofMinutes(5));
    }
}
