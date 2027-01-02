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

package com.bytechef.platform.ratelimit.boot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/**
 * @author Ivica Cardic
 */
class RateLimitEnvironmentPostProcessorTest {

    private static final String DATA_REDIS_AUTO_CONFIGURATION =
        "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration";

    @ParameterizedTest
    @CsvSource({
        "LOCAL, true", "REDIS, false", "redis, false"
    })
    void testRedisAutoConfigurationIsEnabledOnlyForTheRedisProvider(String provider, boolean excluded) {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("bytechef.plan.enforcement.provider", provider)
            .withProperty("spring.autoconfigure.exclude", "other.AutoConfiguration," + DATA_REDIS_AUTO_CONFIGURATION);

        new RateLimitEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

        String exclude = environment.getProperty("spring.autoconfigure.exclude", "");

        assertThat(exclude).contains("other.AutoConfiguration");
        assertThat(exclude.contains(DATA_REDIS_AUTO_CONFIGURATION)).isEqualTo(excluded);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testRedisHealthIndicatorKeepsItsSetting(boolean enabled) {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("bytechef.plan.enforcement.provider", "REDIS")
            .withProperty("management.health.redis.enabled", String.valueOf(enabled));

        new RateLimitEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.health.redis.enabled", Boolean.class)).isEqualTo(enabled);
    }
}
