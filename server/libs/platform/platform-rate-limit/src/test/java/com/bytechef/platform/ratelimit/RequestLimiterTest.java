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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
final class RequestLimiterTest {

    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final ObjectProvider<MeterRegistry> meterRegistryProvider = new StaticListableBeanFactory(
        Map.of("meterRegistry", meterRegistry)).getBeanProvider(MeterRegistry.class);

    @ParameterizedTest
    @EnumSource(RequestLimitType.class)
    void testWithoutLimitsTheRateLimiterIsNotCalled(RequestLimitType requestLimitType) {
        RateLimiter rateLimiter = mock(RateLimiter.class);

        RequestLimiter requestLimiter = new RequestLimiter(
            tenantId -> PlanLimits.UNLIMITED, rateLimiter, meterRegistryProvider);

        assertThat(requestLimiter.isLimited(requestLimitType)).isFalse();
        assertThat(requestLimiter.tryConsume(requestLimitType)).isEqualTo(RateLimitDecision.ALLOWED);

        verifyNoInteractions(rateLimiter);
    }

    @Test
    void testTenantsDoNotShareABucket() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(1, 1, null, null, 1, 1, null));

        assertThat(isAllowed(requestLimiter, "tenant1", RequestLimitType.API)).isTrue();
        assertThat(isAllowed(requestLimiter, "tenant1", RequestLimitType.API)).isFalse();
        assertThat(isAllowed(requestLimiter, "tenant2", RequestLimitType.API)).isTrue();
    }

    @Test
    void testTypesDoNotShareABucket() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(1, 1, 1, null, 1, 1, null));

        for (RequestLimitType requestLimitType : RequestLimitType.values()) {
            assertThat(isAllowed(requestLimiter, "tenant1", requestLimitType)).isTrue();
            assertThat(isAllowed(requestLimiter, "tenant1", requestLimitType)).isFalse();
        }
    }

    @Test
    void testConnectedUsersDoNotShareABucket() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(null, null, 1, null, null, 1, null));

        assertThat(isConnectedUserAllowed(requestLimiter, "tenant1", 1)).isTrue();
        assertThat(isConnectedUserAllowed(requestLimiter, "tenant1", 1)).isFalse();
        assertThat(isConnectedUserAllowed(requestLimiter, "tenant1", 2)).isTrue();
        assertThat(isConnectedUserAllowed(requestLimiter, "tenant2", 1)).isTrue();

        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .tag("limit", "connected_user")
                .counter()
                .count()).isEqualTo(1);
        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .counter()
                .getId()
                .getTags()).hasSize(1);
    }

    @Test
    void testWithoutAConnectedUserLimitTheRateLimiterIsNotCalled() {
        RateLimiter rateLimiter = mock(RateLimiter.class);

        RequestLimiter requestLimiter = new RequestLimiter(
            tenantId -> new PlanLimits(1, 1, null, null, 1, 1, null), rateLimiter, meterRegistryProvider);

        assertThat(requestLimiter.tryConsumeConnectedUser(1)).isEqualTo(RateLimitDecision.ALLOWED);

        verifyNoInteractions(rateLimiter);
    }

    @Test
    void testOnlyTheConfiguredLimitApplies() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(null, null, null, null, 5, 1, null));

        assertThat(requestLimiter.isLimited(RequestLimitType.API)).isFalse();
        assertThat(requestLimiter.isLimited(RequestLimitType.A2A)).isTrue();
        assertThat(requestLimiter.isLimited(RequestLimitType.MCP)).isTrue();
        assertThat(requestLimiter.isLimited(RequestLimitType.SYNC)).isTrue();
    }

    @Test
    void testRejectionsAreCountedByLimitWithoutTheTenant() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(1, null, null, null, null, 1, null));

        isAllowed(requestLimiter, "tenant1", RequestLimitType.API);
        isAllowed(requestLimiter, "tenant1", RequestLimitType.API);
        isAllowed(requestLimiter, "tenant1", RequestLimitType.API);

        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .tag("limit", "api")
                .counter()
                .count()).isEqualTo(2);
        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .counter()
                .getId()
                .getTags()).hasSize(1);
    }

    @Test
    void testRequestsThatCouldNotBeCheckedAreAllowedAndCounted() {
        RequestLimiter requestLimiter = new RequestLimiter(
            tenantId -> new PlanLimits(1, 1, null, null, 1, 1, null),
            (key, rateLimitPolicy) -> RateLimitDecision.UNCHECKED,
            meterRegistryProvider);

        assertThat(isAllowed(requestLimiter, "tenant1", RequestLimitType.MCP)).isTrue();
        assertThat(isAllowed(requestLimiter, "tenant1", RequestLimitType.MCP)).isTrue();

        assertThat(
            meterRegistry.get(RequestLimiter.UNCHECKED_COUNTER)
                .tag("limit", "mcp")
                .counter()
                .count()).isEqualTo(2);
        assertThat(meterRegistry.find(RequestLimiter.REJECTION_COUNTER)
            .counter()).isNull();
    }

    @Test
    void testCheckedRequestsAreNotCountedAsUnchecked() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(1, 1, null, null, 1, 1, null));

        isAllowed(requestLimiter, "tenant1", RequestLimitType.API);
        isAllowed(requestLimiter, "tenant1", RequestLimitType.API);

        assertThat(meterRegistry.find(RequestLimiter.UNCHECKED_COUNTER)
            .counter()).isNull();
    }

    @Test
    void testConsumeIfAvailableTakesFromTheLimitWithoutRecordingARejection() {
        RequestLimiter requestLimiter = createRequestLimiter(new PlanLimits(null, 2, null, null, null, 1, null));

        assertThat(requestLimiter.consumeIfAvailable(RequestLimitType.RUN)
            .allowed()).isTrue();
        assertThat(requestLimiter.consumeIfAvailable(RequestLimitType.RUN)
            .allowed()).isTrue();
        assertThat(requestLimiter.consumeIfAvailable(RequestLimitType.RUN)
            .allowed()).isFalse();

        assertThat(meterRegistry.find(RequestLimiter.REJECTION_COUNTER)
            .counter()).isNull();

        assertThat(requestLimiter.tryConsume(RequestLimitType.RUN)
            .allowed()).isFalse();
        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .tag("limit", "run")
                .counter()
                .count()).isEqualTo(1);
    }

    @Test
    void testConcurrentRunRejectionsHaveTheirOwnLabel() {
        RequestLimiter requestLimiter = createRequestLimiter(PlanLimits.UNLIMITED);

        requestLimiter.recordConcurrentRunRejection(5);

        assertThat(
            meterRegistry.get(RequestLimiter.REJECTION_COUNTER)
                .tag("limit", "concurrent_run")
                .counter()
                .count()).isEqualTo(1);
    }

    private RequestLimiter createRequestLimiter(PlanLimits planLimits) {
        return new RequestLimiter(tenantId -> planLimits, new LocalRateLimiter(), meterRegistryProvider);
    }

    private static boolean isConnectedUserAllowed(
        RequestLimiter requestLimiter, String tenantId, long connectedUserId) {

        RateLimitDecision rateLimitDecision = TenantContext.callWithTenantId(
            tenantId, () -> requestLimiter.tryConsumeConnectedUser(connectedUserId));

        return rateLimitDecision.allowed();
    }

    private static boolean isAllowed(
        RequestLimiter requestLimiter, String tenantId, RequestLimitType requestLimitType) {

        RateLimitDecision rateLimitDecision = TenantContext.callWithTenantId(
            tenantId, () -> requestLimiter.tryConsume(requestLimitType));

        return rateLimitDecision.allowed();
    }
}
