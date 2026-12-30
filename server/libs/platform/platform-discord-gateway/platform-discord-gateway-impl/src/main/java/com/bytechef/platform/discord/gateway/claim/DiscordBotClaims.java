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

import com.bytechef.cache.CompareAndSetCaches;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * @author Ivica Cardic
 */
public class DiscordBotClaims {

    private final CacheManager cacheManager;
    private final String cacheName;
    private final String serverId;

    @SuppressFBWarnings("EI")
    public DiscordBotClaims(CacheManager cacheManager, String cacheName, String serverId) {
        this.cacheManager = cacheManager;
        this.cacheName = cacheName;
        this.serverId = serverId;
    }

    public boolean claimOrRenew(String botId) {
        Cache cache = getCache();

        cache.putIfAbsent(botId, serverId);

        return CompareAndSetCaches.replace(cache, botId, serverId, serverId);
    }

    public void release(String botId) {
        CompareAndSetCaches.evict(getCache(), botId, serverId);
    }

    private Cache getCache() {
        return Objects.requireNonNull(cacheManager.getCache(cacheName), cacheName);
    }
}
