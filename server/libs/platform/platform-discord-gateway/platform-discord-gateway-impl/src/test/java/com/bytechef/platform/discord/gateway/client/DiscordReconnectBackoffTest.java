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

package com.bytechef.platform.discord.gateway.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DiscordReconnectBackoffTest {

    @Test
    void testDoublesUpToTheMaximumAndStartsOver() {
        DiscordReconnectBackoff discordReconnectBackoff = new DiscordReconnectBackoff(
            Duration.ofSeconds(1), Duration.ofSeconds(300), () -> 0);

        assertThat(
            Stream.generate(discordReconnectBackoff::next)
                .limit(11)
                .map(Duration::toSeconds))
                    .containsExactly(1L, 2L, 4L, 8L, 16L, 32L, 64L, 128L, 256L, 300L, 300L);

        discordReconnectBackoff.reset();

        assertThat(discordReconnectBackoff.next()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void testTakesOffUpToHalf() {
        DiscordReconnectBackoff discordReconnectBackoff = new DiscordReconnectBackoff(
            Duration.ofSeconds(1), Duration.ofSeconds(300), () -> 1);

        assertThat(discordReconnectBackoff.next()).isEqualTo(Duration.ofMillis(500));
        assertThat(discordReconnectBackoff.next()).isEqualTo(Duration.ofSeconds(1));
    }
}
