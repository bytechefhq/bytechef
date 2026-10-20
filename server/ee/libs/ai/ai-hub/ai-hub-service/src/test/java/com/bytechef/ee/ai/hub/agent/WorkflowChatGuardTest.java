/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard.AdmissionResult;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowChatGuardTest {

    private static final String OTHER_THREAD_ID = "00000000-0000-0000-0000-000000000002";
    private static final String THREAD_ID = "00000000-0000-0000-0000-000000000001";

    @Test
    void testFirstTurnIsAdmitted() {
        WorkflowChatGuard workflowChatGuard = createGuard();

        AdmissionResult result = workflowChatGuard.tryAdmit(THREAD_ID);

        assertThat(result).isInstanceOf(AdmissionResult.Admit.class);
    }

    @Test
    void testSecondTurnAfterCooldownElapsedIsAdmitted() {
        MutableClock clock = new MutableClock(Instant.parse("2026-10-20T10:00:00Z"));
        WorkflowChatGuard workflowChatGuard = new WorkflowChatGuard(
            new ConcurrentMapCacheManager(WorkflowChatGuard.LAST_TURN_CACHE_NAME), clock);

        workflowChatGuard.tryAdmit(THREAD_ID);

        clock.advance(Duration.ofMillis(WorkflowChatGuard.RATE_LIMIT_MIN_INTERVAL_MS - 1));

        assertThat(workflowChatGuard.tryAdmit(THREAD_ID)).isInstanceOf(AdmissionResult.RateLimited.class);

        clock.advance(Duration.ofMillis(1));

        AdmissionResult result = workflowChatGuard.tryAdmit(THREAD_ID);

        assertThat(result).isInstanceOf(AdmissionResult.Admit.class);
    }

    @Test
    void testSecondTurnDuringCooldownIsRateLimited() {
        WorkflowChatGuard workflowChatGuard = createGuard();

        workflowChatGuard.tryAdmit(THREAD_ID);

        AdmissionResult result = workflowChatGuard.tryAdmit(THREAD_ID);

        assertThat(result).isInstanceOf(AdmissionResult.RateLimited.class);

        AdmissionResult.RateLimited rateLimited = (AdmissionResult.RateLimited) result;

        assertThat(rateLimited.cooldownRemaining()).isLessThanOrEqualTo(
            Duration.ofMillis(WorkflowChatGuard.RATE_LIMIT_MIN_INTERVAL_MS));
        assertThat(rateLimited.cooldownRemaining()).isPositive();
    }

    @Test
    void testIndependentChatsDoNotInterfere() {
        WorkflowChatGuard workflowChatGuard = createGuard();

        workflowChatGuard.tryAdmit(THREAD_ID);

        AdmissionResult result = workflowChatGuard.tryAdmit(OTHER_THREAD_ID);

        assertThat(result).isInstanceOf(AdmissionResult.Admit.class);
    }

    @Test
    void testChatsSharingANumericIdAcrossTenantsDoNotShareACooldown() {
        WorkflowChatGuard workflowChatGuard = createGuard();

        AiHubChat tenantOneChat = createChat(1L, THREAD_ID);
        AiHubChat tenantTwoChat = createChat(1L, OTHER_THREAD_ID);

        workflowChatGuard.tryAdmit(tenantOneChat.getThreadId());

        AdmissionResult result = workflowChatGuard.tryAdmit(tenantTwoChat.getThreadId());

        assertThat(result).isInstanceOf(AdmissionResult.Admit.class);
        assertThat(workflowChatGuard.tryAdmit(tenantOneChat.getThreadId()))
            .isInstanceOf(AdmissionResult.RateLimited.class);
    }

    @Test
    void testRateLimitedUserFacingMessageIncludesCountdown() {
        WorkflowChatGuard workflowChatGuard = createGuard();

        workflowChatGuard.tryAdmit(THREAD_ID);

        AdmissionResult.RateLimited rateLimited = (AdmissionResult.RateLimited) workflowChatGuard.tryAdmit(THREAD_ID);

        assertThat(rateLimited.userFacingMessage()).contains("Wait");
        assertThat(rateLimited.userFacingMessage()).contains("seconds");
    }

    @Test
    void testAdmitResultUserFacingMessageIsNull() {
        assertThat(AdmissionResult.admit()
            .userFacingMessage()).isNull();
    }

    @Test
    void testRegistryHasNoInFlightCache() {
        assertThat(WorkflowChatGuard.class.getDeclaredFields())
            .extracting(Field::getName)
            .doesNotContain("IN_FLIGHT_CACHE_NAME");
    }

    private static AiHubChat createChat(long chatId, String threadId) {
        AiHubChat aiHubChat = new AiHubChat(1L);

        aiHubChat.setId(chatId);
        aiHubChat.setThreadId(threadId);

        return aiHubChat;
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private static WorkflowChatGuard createGuard() {
        ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(WorkflowChatGuard.LAST_TURN_CACHE_NAME);

        return new WorkflowChatGuard(cacheManager);
    }
}
