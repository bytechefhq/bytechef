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

import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class JobRunLimiter {

    private final ObjectProvider<PlanLimitsProvider> planLimitsProviderProvider;
    private final PrincipalJobService principalJobService;
    private final ObjectProvider<RequestLimiter> requestLimiterProvider;

    @SuppressFBWarnings("EI")
    public JobRunLimiter(
        ObjectProvider<PlanLimitsProvider> planLimitsProviderProvider, PrincipalJobService principalJobService,
        ObjectProvider<RequestLimiter> requestLimiterProvider) {

        this.planLimitsProviderProvider = planLimitsProviderProvider;
        this.principalJobService = principalJobService;
        this.requestLimiterProvider = requestLimiterProvider;
    }

    public void checkConcurrentRuns(JobStartSource jobStartSource) {
        if (jobStartSource == JobStartSource.AGENT || jobStartSource == JobStartSource.TRIGGER) {
            return;
        }

        PlanLimits planLimits = getPlanLimits();

        Integer maxConcurrentExecutions = planLimits.maxConcurrentExecutions();

        if (maxConcurrentExecutions == null) {
            return;
        }

        principalJobService.lockActiveRuns();

        Instant now = Instant.now();
        Duration staleExecutionAfter = Objects.requireNonNull(planLimits.staleExecutionAfter(), "staleExecutionAfter");

        if (principalJobService.hasMoreActiveRunsThan(maxConcurrentExecutions, now.minus(staleExecutionAfter))) {
            requestLimiterProvider.ifAvailable(
                requestLimiter -> requestLimiter.recordConcurrentRunRejection(maxConcurrentExecutions));

            throw RunLimitExceededException.ofConcurrentRuns();
        }
    }

    public void checkRunRate(JobStartSource jobStartSource) {
        if (jobStartSource == JobStartSource.REQUEST) {
            return;
        }

        RequestLimiter requestLimiter = requestLimiterProvider.getIfAvailable();

        if (requestLimiter == null) {
            return;
        }

        if (jobStartSource == JobStartSource.TRIGGER) {
            requestLimiter.consumeIfAvailable(RequestLimitType.RUN);

            return;
        }

        RateLimitDecision rateLimitDecision = requestLimiter.tryConsume(RequestLimitType.RUN);

        if (!rateLimitDecision.allowed()) {
            throw RunLimitExceededException.ofRunRate(
                Duration.ofSeconds(rateLimitDecision.getRetryAfterSeconds()));
        }
    }

    private PlanLimits getPlanLimits() {
        PlanLimitsProvider planLimitsProvider = planLimitsProviderProvider.getIfAvailable();

        if (planLimitsProvider == null) {
            return PlanLimits.UNLIMITED;
        }

        return planLimitsProvider.getPlanLimits(TenantContext.getCurrentTenantId());
    }
}
