/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.cache.SharedCaches;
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
        return SharedCaches.of(WebhookResumeRegistry.CACHE_NAME, WorkflowChatGuard.LAST_TURN_CACHE_NAME)
            .withTimeToLive(WebhookResumeRegistry.CACHE_NAME, Duration.ofMinutes(30))
            .withTimeToLive(WorkflowChatGuard.LAST_TURN_CACHE_NAME, Duration.ofMinutes(5));
    }
}
