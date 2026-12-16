/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.recorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiUsageRecorderTest {

    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testSavesInTheTenantOfTheEvent() {
        List<String> tenantIds = new CopyOnWriteArrayList<>();

        AiUsageRecorder aiUsageRecorder = createRecorder(
            aiUsageEvent -> tenantIds.add(TenantContext.getCurrentTenantId()));

        try {
            TenantContext.setCurrentTenantId("acme");

            AiUsageEvent aiUsageEvent = createEvent();

            TenantContext.resetCurrentTenantId();

            AiUsageEventPublisher.publish(aiUsageEvent);
        } finally {
            aiUsageRecorder.destroy();
        }

        assertThat(tenantIds).containsExactly("acme");
    }

    @Test
    void testCountsAFailedSave() {
        AiUsageRecorder aiUsageRecorder = createRecorder(aiUsageEvent -> {
            throw new IllegalStateException("unavailable");
        });

        try {
            AiUsageEventPublisher.publish(createEvent());

            Counter counter = meterRegistry.counter("bytechef.ai.usage.failures");

            await().untilAsserted(() -> assertThat(counter.count()).isEqualTo(1));
        } finally {
            aiUsageRecorder.destroy();
        }
    }

    @Test
    void testStopsListeningWhenDestroyed() {
        List<AiUsageEvent> aiUsageEvents = new CopyOnWriteArrayList<>();

        AiUsageRecorder aiUsageRecorder = createRecorder(aiUsageEvents::add);

        aiUsageRecorder.destroy();

        AiUsageEventPublisher.publish(createEvent());

        assertThat(aiUsageEvents).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private AiUsageRecorder createRecorder(AiUsageService aiUsageService) {
        ObjectProvider<MeterRegistry> meterRegistryProvider = mock(ObjectProvider.class);

        when(meterRegistryProvider.getIfAvailable()).thenReturn(meterRegistry);

        AiUsageRecorder aiUsageRecorder = new AiUsageRecorder(aiUsageService, meterRegistryProvider);

        aiUsageRecorder.afterPropertiesSet();

        return aiUsageRecorder;
    }

    private static AiUsageEvent createEvent() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.OTHER)
            .build();

        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150, Instant.now());
    }
}
