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

package com.bytechef.platform.discord.gateway.claim;

import static org.mockito.Mockito.mock;

import com.bytechef.cache.SharedCaches;
import com.bytechef.ee.cache.invalidation.config.SharedCacheConfiguration;
import com.bytechef.message.broker.MessageBroker;
import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.testcontainers.containers.GenericContainer;

/**
 * @author Ivica Cardic
 */
public final class SharedCacheContextRunners {

    private SharedCacheContextRunners() {
    }

    public static ApplicationContextRunner create(
        GenericContainer<?> redis, String cacheName, Duration timeToLive) {

        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class))
            .withUserConfiguration(SharedCacheConfiguration.class)
            .withBean("cacheManager", CacheManager.class, CaffeineCacheManager::new)
            .withBean(MessageBroker.class, () -> mock(MessageBroker.class))
            .withBean(
                "sharedCaches", SharedCaches.class, () -> SharedCaches.of(cacheName)
                    .withTimeToLive(cacheName, timeToLive))
            .withPropertyValues(
                "bytechef.edition=EE", "bytechef.cache.provider=redis", "bytechef.message-broker.provider=MEMORY",
                "spring.data.redis.host=" + redis.getHost(), "spring.data.redis.port=" + redis.getMappedPort(6379));
    }
}
