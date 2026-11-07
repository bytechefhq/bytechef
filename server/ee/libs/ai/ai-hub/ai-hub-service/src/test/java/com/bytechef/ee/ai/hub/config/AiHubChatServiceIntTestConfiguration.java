/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@Import(AiHubIntTestConfiguration.class)
public class AiHubChatServiceIntTestConfiguration {

    @Bean
    AiHubChatService aiHubChatService(
        AiHubChatRepository aiHubChatRepository, AiHubToolApprovalRepository aiHubToolApprovalRepository,
        PlatformTransactionManager transactionManager, ApplicationEventPublisher eventPublisher) {

        AiHubSessionMemory aiHubSessionMemory = new AiHubSessionMemory(
            InMemorySessionRepository.builder()
                .build(),
            null);
        WebhookResumeRegistry webhookResumeRegistry = new WebhookResumeRegistry(
            new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));

        return new AiHubChatServiceImpl(
            aiHubChatRepository, new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository), aiHubSessionMemory,
            new InFlightAiHubRunRegistry(), transactionManager, webhookResumeRegistry, eventPublisher);
    }
}
