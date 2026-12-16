/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.recorder;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventListener;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AiUsageRecorder implements AiUsageEventListener, InitializingBean, DisposableBean {

    private static final int AWAIT_TERMINATION_SECONDS = 10;
    private static final int POOL_SIZE = 2;
    private static final int QUEUE_CAPACITY = 10_000;

    private static final Logger log = LoggerFactory.getLogger(AiUsageRecorder.class);

    private final AiUsageService aiUsageService;
    private final @Nullable Counter failureCounter;
    private final ThreadPoolTaskExecutor taskExecutor = new ThreadPoolTaskExecutor();

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public AiUsageRecorder(AiUsageService aiUsageService, ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.aiUsageService = aiUsageService;

        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();

        this.failureCounter = meterRegistry == null ? null : meterRegistry.counter("bytechef.ai.usage.failures");
    }

    @Override
    public void afterPropertiesSet() {
        taskExecutor.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        taskExecutor.setCorePoolSize(POOL_SIZE);
        taskExecutor.setMaxPoolSize(POOL_SIZE);
        taskExecutor.setQueueCapacity(QUEUE_CAPACITY);
        taskExecutor.setThreadNamePrefix("ai-usage-");
        taskExecutor.setWaitForTasksToCompleteOnShutdown(true);
        taskExecutor.initialize();

        AiUsageEventPublisher.addListener(this);
    }

    @Override
    public void destroy() {
        AiUsageEventPublisher.removeListener(this);

        taskExecutor.shutdown();
    }

    @Override
    public void onAiUsageEvent(AiUsageEvent aiUsageEvent) {
        try {
            taskExecutor.execute(() -> save(aiUsageEvent));
        } catch (TaskRejectedException exception) {
            fail(aiUsageEvent, exception);
        }
    }

    private void save(AiUsageEvent aiUsageEvent) {
        AiUsageContext aiUsageContext = aiUsageEvent.context();

        try {
            TenantContext.runWithTenantId(aiUsageContext.tenantId(), () -> aiUsageService.save(aiUsageEvent));
        } catch (RuntimeException exception) {
            fail(aiUsageEvent, exception);
        }
    }

    private void fail(AiUsageEvent aiUsageEvent, RuntimeException exception) {
        if (failureCounter != null) {
            failureCounter.increment();
        }

        log.error(
            "Could not save the AI usage of provider {}, model {}", aiUsageEvent.provider(),
            aiUsageEvent.model(), exception);
    }
}
