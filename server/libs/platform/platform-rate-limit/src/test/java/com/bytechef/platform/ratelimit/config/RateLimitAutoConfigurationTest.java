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

package com.bytechef.platform.ratelimit.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Plan.Enforcement.Provider;
import com.bytechef.platform.plan.config.PlatformPlanAutoConfiguration;
import com.bytechef.platform.ratelimit.LocalRateLimiter;
import com.bytechef.platform.ratelimit.RateLimiter;
import com.bytechef.platform.ratelimit.RedisRateLimiter;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.ratelimit.web.RequestLimitFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * @author Ivica Cardic
 */
class RateLimitAutoConfigurationTest {

    @Test
    void testLocalProviderIgnoresRedis() {
        contextRunner(Provider.LOCAL)
            .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .run(context -> assertThat(context.getBean(RateLimiter.class)).isInstanceOf(LocalRateLimiter.class));
    }

    @Test
    void testRedisProviderUsesRedisWithoutConnectingAtStartup() {
        contextRunner(Provider.REDIS)
            .withBean(LettuceConnectionFactory.class, () -> new LettuceConnectionFactory("localhost", 1))
            .run(context -> assertThat(context.getBean(RateLimiter.class)).isInstanceOf(RedisRateLimiter.class));
    }

    @Test
    void testRedisProviderWithoutAConnectionFailsStartup() {
        contextRunner(Provider.REDIS).run(context -> assertThat(context).getFailure()
            .rootCause()
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("bytechef.plan.enforcement.provider=redis needs a Redis connection"));
    }

    @Test
    void testWithoutAPlanLimitsProviderNothingIsRegistered() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RateLimitAutoConfiguration.class))
            .run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean(RequestLimiter.class));
    }

    @Test
    void testFilterRunsAfterTheSecurityFilterInWebApplications() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Plan.Limits limits = applicationProperties.getPlan()
            .getLimits();

        limits.setBurstMultiplier(2);

        new WebApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(PlatformPlanAutoConfiguration.class, RateLimitAutoConfiguration.class))
            .withBean(ApplicationProperties.class, () -> applicationProperties)
            .run(context -> {
                FilterRegistrationBean<?> filterRegistrationBean = context.getBean(FilterRegistrationBean.class);

                assertThat(filterRegistrationBean.getFilter()).isInstanceOf(RequestLimitFilter.class);
                assertThat(filterRegistrationBean.getOrder())
                    .isGreaterThan(SecurityFilterProperties.DEFAULT_FILTER_ORDER);
            });
    }

    private static ApplicationContextRunner contextRunner(Provider provider) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Plan plan = applicationProperties.getPlan();

        ApplicationProperties.Plan.Enforcement enforcement = plan.getEnforcement();

        enforcement.setProvider(provider);

        ApplicationProperties.Plan.Limits limits = plan.getLimits();

        limits.setBurstMultiplier(2);

        return new ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(PlatformPlanAutoConfiguration.class, RateLimitAutoConfiguration.class))
            .withBean(ApplicationProperties.class, () -> applicationProperties);
    }
}
