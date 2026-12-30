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

import com.bytechef.platform.discord.gateway.client.DiscordCloseCodes.Action;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class DiscordCloseCodesTest {

    @ParameterizedTest
    @CsvSource({
        "1000, IDENTIFY", "1001, IDENTIFY", "1006, RESUME", "4000, RESUME", "4001, RESUME", "4002, RESUME",
        "4003, RESUME", "4004, STOP", "4005, RESUME", "4007, IDENTIFY", "4008, RESUME", "4009, IDENTIFY",
        "4010, STOP", "4011, STOP", "4012, STOP", "4013, STOP", "4014, DROP_MESSAGE_CONTENT"
    })
    void testGetAction(int closeCode, Action action) {
        assertThat(DiscordCloseCodes.getAction(closeCode)).isEqualTo(action);
    }
}
