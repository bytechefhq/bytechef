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

package com.bytechef.platform.ratelimit;

import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class RequestLimiter {

    static final String CONCURRENT_RUN_LABEL = "concurrent_run";
    static final String REJECTION_COUNTER = "bytechef_plan_limit_rejection";
    static final String UNCHECKED_COUNTER = "bytechef_plan_limit_unchecked";

    private static final Logger log = LoggerFactory.getLogger(RequestLimiter.class);

    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final PlanLimitsProvider planLimitsProvider;
    private final RateLimiter rateLimiter;
    private final WarningThrottle warningThrottle = new WarningThrottle();

    @SuppressFBWarnings("EI")
    public RequestLimiter(
        PlanLimitsProvider planLimitsProvider, RateLimiter rateLimiter,
        ObjectProvider<MeterRegistry> meterRegistryProvider) {

        this.meterRegistryProvider = meterRegistryProvider;
        this.planLimitsProvider = planLimitsProvider;
        this.rateLimiter = rateLimiter;
    }

    public boolean isLimited(RequestLimitType requestLimitType) {
        PlanLimits planLimits = planLimitsProvider.getPlanLimits(TenantContext.getCurrentTenantId());

        return requestLimitType.getRequestsPerMinute(planLimits) != null;
    }

    public void recordConcurrentRunRejection(int maxConcurrentExecutions) {
        String tenantId = TenantContext.getCurrentTenantId();

        increment(REJECTION_COUNTER, CONCURRENT_RUN_LABEL);

        if (warningThrottle.tryAcquire(CONCURRENT_RUN_LABEL + ":" + tenantId)) {
            log.warn("Tenant {} reached its limit of {} concurrent workflow runs", tenantId, maxConcurrentExecutions);
        }
    }

    public RateLimitDecision tryConsume(RequestLimitType requestLimitType) {
        RateLimitDecision rateLimitDecision = consumeIfAvailable(requestLimitType);

        if (!rateLimitDecision.allowed()) {
            recordRejection(requestLimitType);
        }

        return rateLimitDecision;
    }

    public RateLimitDecision tryConsumeConnectedUser(long connectedUserId) {
        String tenantId = TenantContext.getCurrentTenantId();

        RateLimitDecision rateLimitDecision = consumeIfAvailable(
            RequestLimitType.CONNECTED_USER, tenantId, tenantId + ":" + connectedUserId);

        if (!rateLimitDecision.allowed()) {
            String label = RequestLimitType.CONNECTED_USER.getLabel();

            increment(REJECTION_COUNTER, label);

            if (warningThrottle.tryAcquire(label + ":" + tenantId)) {
                log.warn("Connected user {} of tenant {} reached the request limit", connectedUserId, tenantId);
            }
        }

        return rateLimitDecision;
    }

    public RateLimitDecision consumeIfAvailable(RequestLimitType requestLimitType) {
        String tenantId = TenantContext.getCurrentTenantId();

        return consumeIfAvailable(requestLimitType, tenantId, tenantId);
    }

    private RateLimitDecision consumeIfAvailable(
        RequestLimitType requestLimitType, String tenantId, String bucketId) {

        PlanLimits planLimits = planLimitsProvider.getPlanLimits(tenantId);

        Integer requestsPerMinute = requestLimitType.getRequestsPerMinute(planLimits);

        if (requestsPerMinute == null) {
            return RateLimitDecision.ALLOWED;
        }

        String key = requestLimitType.getLabel() + ":" + bucketId;

        RateLimitDecision rateLimitDecision = rateLimiter.tryConsume(
            key, new RateLimitPolicy(requestsPerMinute, planLimits.burstMultiplier()));

        if (!rateLimitDecision.checked()) {
            increment(UNCHECKED_COUNTER, requestLimitType.getLabel());
        }

        return rateLimitDecision;
    }

    private void increment(String counterName, String label) {
        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();

        if (meterRegistry != null) {
            Counter.builder(counterName)
                .tag("limit", label)
                .register(meterRegistry)
                .increment();
        }
    }

    private void recordRejection(RequestLimitType requestLimitType) {
        String label = requestLimitType.getLabel();
        String tenantId = TenantContext.getCurrentTenantId();

        increment(REJECTION_COUNTER, label);

        if (warningThrottle.tryAcquire(label + ":" + tenantId)) {
            PlanLimits planLimits = planLimitsProvider.getPlanLimits(tenantId);

            log.warn(
                "Tenant {} reached its {} limit of {} per minute", tenantId, label,
                requestLimitType.getRequestsPerMinute(planLimits));
        }
    }
}
