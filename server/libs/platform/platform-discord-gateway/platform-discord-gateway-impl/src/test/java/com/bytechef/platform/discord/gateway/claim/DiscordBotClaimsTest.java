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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;

/**
 * @author Ivica Cardic
 */
class DiscordBotClaimsTest {

    private final CacheManager cacheManager = new CaffeineCacheManager();
    private final DiscordBotClaims firstDiscordBotClaims = new DiscordBotClaims(cacheManager, "claims", "server-1");
    private final DiscordBotClaims secondDiscordBotClaims = new DiscordBotClaims(cacheManager, "claims", "server-2");

    @Test
    void testFirstServerWinsAndRenews() {
        assertThat(firstDiscordBotClaims.claimOrRenew("bot-1")).isTrue();
        assertThat(secondDiscordBotClaims.claimOrRenew("bot-1")).isFalse();
        assertThat(firstDiscordBotClaims.claimOrRenew("bot-1")).isTrue();
        assertThat(secondDiscordBotClaims.claimOrRenew("bot-2")).isTrue();
    }

    @Test
    void testReleasedBotGoesToTheOtherServer() {
        firstDiscordBotClaims.claimOrRenew("bot-1");
        firstDiscordBotClaims.release("bot-1");

        assertThat(secondDiscordBotClaims.claimOrRenew("bot-1")).isTrue();
    }

    @Test
    void testReleaseByAFormerOwnerChangesNothing() {
        secondDiscordBotClaims.claimOrRenew("bot-1");
        firstDiscordBotClaims.release("bot-1");

        assertThat(firstDiscordBotClaims.claimOrRenew("bot-1")).isFalse();
        assertThat(secondDiscordBotClaims.claimOrRenew("bot-1")).isTrue();
    }
}
