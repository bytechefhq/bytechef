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

package com.bytechef.component.microsoft.teams.bot.connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotConnectionTest {

    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final Parameters parameters = MockParametersFactory.create(
        Map.of("tenantId", "tenant-1", "clientId", "app-1", "clientSecret", "secret"));

    @Test
    void testApplySendsTheTokenOfTheBot() {
        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenReturn("token-1");

        ApplyResponse applyResponse = MicrosoftTeamsBotConnection.apply(parameters, botFrameworkTokens);

        assertEquals(Map.of("Authorization", List.of("Bearer token-1")), applyResponse.getHeaders());
        assertEquals(Map.of(), applyResponse.getQueryParameters());
    }

    @Test
    void testApplyFailsWithTheErrorOfTheToken() {
        IllegalStateException tokenException = new IllegalStateException("status 401, error invalid_client");

        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenThrow(tokenException);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> MicrosoftTeamsBotConnection.apply(parameters, botFrameworkTokens));

        assertEquals(tokenException, exception);
    }
}
