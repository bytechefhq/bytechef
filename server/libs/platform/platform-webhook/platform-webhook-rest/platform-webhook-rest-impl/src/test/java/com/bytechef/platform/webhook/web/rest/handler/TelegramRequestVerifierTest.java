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

package com.bytechef.platform.webhook.web.rest.handler;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.connection.domain.Connection;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class TelegramRequestVerifierTest {

    private static final String BOT_TOKEN = "1234567890:token";
    private static final String TRIGGER_SECRET_TOKEN =
        "0673018e40d9f6a2b0f10d9a50c6b863ed087cfd67136959d7a9cc2c457651dc";

    @Test
    void testTheTriggerSecretTokenIsTheOneTheTriggerRegisters() {
        assertThat(TelegramRequestVerifier.getTriggerSecretToken(BOT_TOKEN)).isEqualTo(TRIGGER_SECRET_TOKEN);
    }

    @Test
    void testEachSecretTokenIsAcceptedOnlyInItsPlace() {
        Connection connection = connection(Map.of("botToken", BOT_TOKEN, "webhookSecretToken", "chosen"));

        assertThat(TelegramRequestVerifier.isSentToTrigger(connection, TRIGGER_SECRET_TOKEN)).isTrue();
        assertThat(TelegramRequestVerifier.isSentToTrigger(connection, "chosen")).isFalse();
        assertThat(TelegramRequestVerifier.isSentToInteractivityUrl(connection, "chosen")).isTrue();
        assertThat(TelegramRequestVerifier.isSentToInteractivityUrl(connection, TRIGGER_SECRET_TOKEN)).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", " ", "other"
    })
    void testAMissingOrWrongHeaderIsRefused(String secretToken) {
        Connection connection = connection(Map.of("botToken", BOT_TOKEN, "webhookSecretToken", "chosen"));

        assertThat(TelegramRequestVerifier.isSentToTrigger(connection, secretToken)).isFalse();
        assertThat(TelegramRequestVerifier.isSentToInteractivityUrl(connection, secretToken)).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", " "
    })
    void testAConnectionWithoutSecretsRefusesEveryHeader(String secretToken) {
        Connection blankConnection = connection(Map.of("botToken", " ", "webhookSecretToken", " "));
        Connection emptyConnection = connection(Map.of());

        assertThat(TelegramRequestVerifier.isSentToTrigger(blankConnection, secretToken)).isFalse();
        assertThat(TelegramRequestVerifier.isSentToInteractivityUrl(blankConnection, secretToken)).isFalse();
        assertThat(TelegramRequestVerifier.isSentToTrigger(emptyConnection, secretToken)).isFalse();
        assertThat(TelegramRequestVerifier.isSentToInteractivityUrl(emptyConnection, secretToken)).isFalse();
    }

    private static Connection connection(Map<String, Object> parameters) {
        Connection connection = new Connection();

        connection.setId(10L);
        connection.setParameters(parameters);

        return connection;
    }
}
