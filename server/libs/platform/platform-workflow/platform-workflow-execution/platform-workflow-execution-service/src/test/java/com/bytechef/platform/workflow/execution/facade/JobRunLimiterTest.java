/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import com.bytechef.platform.ratelimit.LocalRateLimiter;
import com.bytechef.platform.ratelimit.RateLimiter;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class JobRunLimiterTest {

    private static final Duration STALE_EXECUTION_AFTER = Duration.ofHours(25);

    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final PrincipalJobService principalJobService = mock(PrincipalJobService.class);

    @ParameterizedTest
    @EnumSource(JobStartSource.class)
    void testWithoutLimitsThereIsNoLockNoCountAndNoRateLimiterCall(JobStartSource jobStartSource) {
        RateLimiter rateLimiter = mock(RateLimiter.class);

        JobRunLimiter jobRunLimiter = createJobRunLimiter(PlanLimits.UNLIMITED, rateLimiter);

        jobRunLimiter.checkRunRate(jobStartSource);
        jobRunLimiter.checkConcurrentRuns(jobStartSource);

        verifyNoInteractions(principalJobService, rateLimiter);
    }

    @ParameterizedTest
    @EnumSource(value = JobStartSource.class, names = {
        "AGENT", "REQUEST_ITEM", "TRIGGER"
    })
    void testStartsThatAreNeverRefusedForConcurrencyDoNotLock(JobStartSource jobStartSource) {
        JobRunLimiter jobRunLimiter = createJobRunLimiter(
            new PlanLimits(null, null, null, 1, null, 1, STALE_EXECUTION_AFTER), new LocalRateLimiter());

        jobRunLimiter.checkConcurrentRuns(jobStartSource);

        verifyNoInteractions(principalJobService);
    }

    @ParameterizedTest
    @EnumSource(value = JobStartSource.class, names = {
        "CALLER", "REQUEST"
    })
    void testAConcurrentRunRefusalLocksBeforeItCountsAndIsRecorded(JobStartSource jobStartSource) {
        when(principalJobService.hasMoreActiveRunsThan(eq(2), any(), any())).thenReturn(true);

        JobRunLimiter jobRunLimiter = createJobRunLimiter(
            new PlanLimits(null, null, null, 2, null, 1, STALE_EXECUTION_AFTER), new LocalRateLimiter());

        assertThatThrownBy(() -> jobRunLimiter.checkConcurrentRuns(jobStartSource))
            .isInstanceOf(RunLimitExceededException.class)
            .isNotInstanceOf(IllegalArgumentException.class);

        InOrder inOrder = inOrder(principalJobService);

        inOrder.verify(principalJobService)
            .lockActiveRuns();
        inOrder.verify(principalJobService)
            .hasMoreActiveRunsThan(eq(2), any(), any());

        assertThat(getRejectionCount("concurrent_run")).isEqualTo(1);
    }

    @Test
    void testARunRateRefusalIsRecordedOnlyForStartsThatAreRefused() {
        JobRunLimiter jobRunLimiter = createJobRunLimiter(
            new PlanLimits(null, 1, null, null, null, 1, null), new LocalRateLimiter());

        jobRunLimiter.checkRunRate(JobStartSource.TRIGGER);
        jobRunLimiter.checkRunRate(JobStartSource.TRIGGER);

        assertThat(meterRegistry.find("bytechef_plan_limit_rejection")
            .counter()).isNull();

        assertThatThrownBy(() -> jobRunLimiter.checkRunRate(JobStartSource.CALLER))
            .isInstanceOf(RunLimitExceededException.class)
            .hasMessageMatching("Workflow run limit reached. Try again in \\d+ seconds.");
        assertThatThrownBy(() -> jobRunLimiter.checkRunRate(JobStartSource.AGENT))
            .isInstanceOf(RunLimitExceededException.class);
        assertThatCode(() -> jobRunLimiter.checkRunRate(JobStartSource.REQUEST)).doesNotThrowAnyException();
        assertThatCode(() -> jobRunLimiter.checkRunRate(JobStartSource.REQUEST_ITEM)).doesNotThrowAnyException();

        assertThat(getRejectionCount("run")).isEqualTo(2);
    }

    private JobRunLimiter createJobRunLimiter(PlanLimits planLimits, RateLimiter rateLimiter) {
        PlanLimitsProvider planLimitsProvider = tenantId -> planLimits;
        StaticListableBeanFactory meterRegistryBeanFactory = new StaticListableBeanFactory(
            Map.of("meterRegistry", meterRegistry));

        RequestLimiter requestLimiter = new RequestLimiter(
            planLimitsProvider, rateLimiter, meterRegistryBeanFactory.getBeanProvider(MeterRegistry.class));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("planLimitsProvider", planLimitsProvider, "requestLimiter", requestLimiter));

        return new JobRunLimiter(
            beanFactory.getBeanProvider(PlanLimitsProvider.class), principalJobService,
            beanFactory.getBeanProvider(RequestLimiter.class));
    }

    private double getRejectionCount(String label) {
        Counter counter = meterRegistry.get("bytechef_plan_limit_rejection")
            .tag("limit", label)
            .counter();

        return counter.count();
    }
}
