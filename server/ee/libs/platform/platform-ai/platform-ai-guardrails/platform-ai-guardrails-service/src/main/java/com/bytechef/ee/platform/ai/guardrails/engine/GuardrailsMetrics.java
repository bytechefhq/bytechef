/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.platform.ai.sensitivedata.SensitiveDataMetrics;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public final class GuardrailsMetrics implements SensitiveDataMetrics {

    static final String COUNTER_NAME = "bytechef_ai_guardrails";

    private final @Nullable MeterRegistry meterRegistry;

    public GuardrailsMetrics(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
    }

    @Override
    public void recordDetectorFailure(String detectorName) {
        record("detector_failed");
    }

    @Override
    public void recordDetectorSkippedOversize(String detectorName) {
        record("detector_skipped_oversize");
    }

    @Override
    public void recordDetectorTimedOut(String detectorName) {
        record("detector_timed_out");
    }

    public void record(String event) {
        if (meterRegistry == null) {
            return;
        }

        Counter counter = Counter.builder(COUNTER_NAME)
            .description("AI guardrail events by type")
            .tag("event", event)
            .register(meterRegistry);

        counter.increment();
    }
}
