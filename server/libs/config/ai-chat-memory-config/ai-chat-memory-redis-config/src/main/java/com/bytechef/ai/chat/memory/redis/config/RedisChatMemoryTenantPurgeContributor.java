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

import com.bytechef.tenant.teardown.TenantPurgeContributor;
import com.bytechef.tenant.util.TenantIdUtils;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import redis.clients.jedis.RedisClient;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;

/**
 * Deletes the keys and the search index of {@link TenantRoutingRedisChatMemoryRepository} for a tenant, and the
 * sessions that the built-in chat memory component keeps for it.
 *
 * @author Ivica Cardic
 */
class RedisChatMemoryTenantPurgeContributor implements TenantPurgeContributor {

    private static final int SCAN_COUNT = 500;

    private final RedisClient redisClient;
    private final @Nullable String sessionKeyPrefix;

    RedisChatMemoryTenantPurgeContributor(RedisClient redisClient, @Nullable String sessionKeyPrefix) {
        this.redisClient = redisClient;
        this.sessionKeyPrefix = sessionKeyPrefix;
    }

    @Override
    public void purge(String tenantId) {
        TenantIdUtils.requireDeletable(tenantId);

        String indexName = TenantRoutingRedisChatMemoryRepository.getIndexName(tenantId);
        Set<String> indexNames = redisClient.ftList();

        if (indexNames.contains(indexName)) {
            redisClient.ftDropIndex(indexName);
        }

        deleteKeys(TenantRoutingRedisChatMemoryRepository.getKeyPrefix(tenantId));

        if (StringUtils.isNotBlank(sessionKeyPrefix)) {
            deleteKeys(sessionKeyPrefix + tenantId + ":");
        }
    }

    private void deleteKeys(String keyPrefix) {
        ScanParams scanParams = new ScanParams().match(keyPrefix + "*")
            .count(SCAN_COUNT);
        String cursor = ScanParams.SCAN_POINTER_START;

        do {
            ScanResult<String> scanResult = redisClient.scan(cursor, scanParams);

            List<String> keys = scanResult.getResult();

            if (!keys.isEmpty()) {
                redisClient.unlink(keys.toArray(new String[0]));
            }

            cursor = scanResult.getCursor();
        } while (!ScanParams.SCAN_POINTER_START.equals(cursor));
    }
}
