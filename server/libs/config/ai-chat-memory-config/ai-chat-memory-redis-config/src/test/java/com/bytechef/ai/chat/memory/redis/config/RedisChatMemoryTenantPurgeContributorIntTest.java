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

package com.bytechef.ai.chat.memory.redis.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.tenant.TenantContext;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.repository.redis.RedisChatMemoryRepository;
import org.springframework.ai.chat.messages.UserMessage;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import redis.clients.jedis.RedisClient;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class RedisChatMemoryTenantPurgeContributorIntTest {

    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    @Test
    void testPurgeDeletesOnlyTheDataOfTheTenant() {
        try (RedisClient redisClient = RedisClient.create(redis.getHost(), redis.getMappedPort(6379))) {
            TenantRoutingRedisChatMemoryRepository chatMemoryRepository = new TenantRoutingRedisChatMemoryRepository(
                tenantId -> RedisChatMemoryRepository.builder()
                    .jedisClient(redisClient)
                    .indexName(TenantRoutingRedisChatMemoryRepository.getIndexName(tenantId))
                    .keyPrefix(TenantRoutingRedisChatMemoryRepository.getKeyPrefix(tenantId))
                    .build());

            for (String tenantId : List.of("000001", "000002")) {
                TenantContext.runWithTenantId(
                    tenantId, () -> chatMemoryRepository.saveAll("conversation", List.of(new UserMessage("hello"))));

                redisClient.set("session:" + tenantId + ":1", "events");
            }

            RedisChatMemoryTenantPurgeContributor redisChatMemoryTenantPurgeContributor =
                new RedisChatMemoryTenantPurgeContributor(redisClient, "session:");

            redisChatMemoryTenantPurgeContributor.purge("000001");
            redisChatMemoryTenantPurgeContributor.purge("000001");

            assertThat(redisClient.keys("*")).hasSize(3)
                .allMatch(key -> key.contains("000002"));
            assertThat(redisClient.ftList()).containsExactly(
                TenantRoutingRedisChatMemoryRepository.getIndexName("000002"));
        }
    }
}
