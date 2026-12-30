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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.botframework.BotFrameworkTokens;
import com.bytechef.platform.connection.domain.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotCardUpdaterTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";

    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final Clock clock = mock(Clock.class);
    private final List<String> updatedActivityIds = new ArrayList<>();

    private MicrosoftTeamsBotCardUpdater cardUpdater;
    private HttpStatus status = HttpStatus.OK;

    @BeforeEach
    void beforeEach() {
        RestClient restClient = RestClient.builder()
            .requestInterceptor((request, body, execution) -> {
                String uri = String.valueOf(request.getURI());

                updatedActivityIds.add(uri.substring(uri.lastIndexOf('/') + 1));

                return new MockClientHttpResponse(new byte[0], status);
            })
            .build();

        cardUpdater = new MicrosoftTeamsBotCardUpdater(
            new MicrosoftTeamsBotClient(botFrameworkTokens, restClient), clock, Runnable::run);

        when(botFrameworkTokens.getToken(anyString(), anyString(), anyString())).thenReturn("bot-token");
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void testClosedTextDoesNotReplaceTheNameOfTheSameCard() {
        scheduleUpdate("A", true);
        scheduleUpdate("A", false);
        scheduleUpdate("B", false);

        assertThat(updatedActivityIds).containsExactly("A", "B");
    }

    @Test
    void testClosedTextReplacesTheCardWhenTheNameWasNotShown() {
        status = HttpStatus.INTERNAL_SERVER_ERROR;

        scheduleUpdate("A", true);

        status = HttpStatus.OK;

        scheduleUpdate("A", false);

        assertThat(updatedActivityIds).containsExactly("A", "A");
    }

    @Test
    void testCardIsRememberedForAShortTime() {
        scheduleUpdate("A", true);

        when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(9)));

        scheduleUpdate("A", false);

        assertThat(updatedActivityIds).containsExactly("A");

        when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(10)));

        scheduleUpdate("A", false);

        assertThat(updatedActivityIds).containsExactly("A", "A");
    }

    @Test
    void testOldestCardIsForgottenWhenTooManyAreRemembered() {
        for (int index = 0; index <= 1000; index++) {
            scheduleUpdate("A" + index, true);
        }

        updatedActivityIds.clear();

        scheduleUpdate("A1", false);
        scheduleUpdate("A1000", false);
        scheduleUpdate("A0", false);

        assertThat(updatedActivityIds).containsExactly("A0");
    }

    private void scheduleUpdate(String activityId, boolean resolved) {
        Connection connection = new Connection();

        connection.setParameters(Map.of("clientId", "app-1", "clientSecret", "secret", "tenantId", "tenant-1"));

        cardUpdater.scheduleUpdate(SERVICE_URL, "C", activityId, List.of(connection), Map.of(), resolved);
    }
}
