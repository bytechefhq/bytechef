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

package com.bytechef.platform.discord.gateway.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class DiscordBotTokenTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "MTIzNDU2Nzg5.abc.def", " MTIzNDU2Nzg5.abc.def "
    })
    void testTheFirstPartIsTheBotId(String token) {
        assertThat(DiscordBotToken.getBotId(token)).isEqualTo("123456789");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "abc", ".abc", "***.abc", "bm90IGEgbnVtYmVy.abc"
    })
    void testAnotherTextHasNoBotId(String token) {
        assertThat(DiscordBotToken.getBotId(token)).isNull();
    }

    @Test
    void testAnotherValueHasNoBotId() {
        assertThat(DiscordBotToken.getBotId(null)).isNull();
        assertThat(DiscordBotToken.getBotId(7)).isNull();
    }
}
