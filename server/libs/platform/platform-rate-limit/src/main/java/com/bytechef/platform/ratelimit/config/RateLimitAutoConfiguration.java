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

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Plan.Enforcement.Provider;
import com.bytechef.platform.ratelimit.LocalRateLimiter;
import com.bytechef.platform.ratelimit.RateLimiter;
import com.bytechef.platform.ratelimit.RedisRateLimiter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class RateLimitAutoConfiguration {

    @Bean
    RateLimiter rateLimiter(
        ApplicationProperties applicationProperties,
        ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider) {

        ApplicationProperties.Plan plan = applicationProperties.getPlan();

        ApplicationProperties.Plan.Enforcement enforcement = plan.getEnforcement();

        if (enforcement.getProvider() != Provider.REDIS) {
            return new LocalRateLimiter();
        }

        if (redisConnectionFactoryProvider.getIfAvailable() instanceof LettuceConnectionFactory connectionFactory) {
            return new RedisRateLimiter(connectionFactory);
        }

        throw new IllegalStateException(
            "bytechef.plan.enforcement.provider=redis needs a Redis connection; check spring.data.redis.*");
    }
}
