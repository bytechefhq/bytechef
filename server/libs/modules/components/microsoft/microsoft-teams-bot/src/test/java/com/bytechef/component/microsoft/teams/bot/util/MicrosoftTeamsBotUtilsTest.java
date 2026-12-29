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

package com.bytechef.component.microsoft.teams.bot.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotUtilsTest {

    private static final Parameters CONNECTION_PARAMETERS = MockParametersFactory.create(
        Map.of("tenantId", "tenant-1", "clientId", "app-1", "clientSecret", "secret"));
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";

    @Test
    void testChannelConversationIdIsOnePathSegment() {
        assertEquals(
            "https://smba.trafficmanager.net/emea/v3/conversations/" +
                "19%3Aabc%40thread.tacv2%3Bmessageid%3D1481567603816/activities",
            MicrosoftTeamsBotUtils.getActivitiesUrl(
                SERVICE_URL, "19:abc@thread.tacv2;messageid=1481567603816", null));
    }

    @Test
    void testReplyToIdIsTheLastPathSegment() {
        assertEquals(
            "https://smba.trafficmanager.net/emea/v3/conversations/C/activities/1%3A%2F2",
            MicrosoftTeamsBotUtils.getActivitiesUrl(SERVICE_URL, "C", "1:/2"));
    }

    @Test
    void testServiceUrlWithoutATrailingSlash() {
        assertEquals(
            "https://smba.trafficmanager.net/emea/v3/conversations/C/activities",
            MicrosoftTeamsBotUtils.getActivitiesUrl("https://smba.trafficmanager.net/emea", "C", ""));
    }

    @Test
    void testIdsCannotChangeThePath() {
        assertEquals(
            "https://smba.trafficmanager.net/emea/v3/conversations/..%2F..%2Fx%3Fa%23b%20c%2B%25/activities",
            MicrosoftTeamsBotUtils.getActivitiesUrl(SERVICE_URL, "../../x?a#b c+%", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ".", "..", " "
    })
    void testDotSegmentsAndBlankConversationIdsAreRefused(String id) {
        assertThrows(
            IllegalArgumentException.class, () -> MicrosoftTeamsBotUtils.getActivitiesUrl(SERVICE_URL, id, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ".", ".."
    })
    void testDotSegmentsAreRefusedAsReplyToId(String id) {
        assertThrows(
            IllegalArgumentException.class, () -> MicrosoftTeamsBotUtils.getActivitiesUrl(SERVICE_URL, "C", id));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "https://evil.example/", "http://smba.trafficmanager.net/emea/",
        "https://smba.trafficmanager.net.evil.example/",
        "https://smba.infra.gcc.teams.microsoft.com/teams", "https://smba.trafficmanager.net/emea/../x/"
    })
    void testOtherServiceAddressesAreRefused(String serviceUrl) {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> MicrosoftTeamsBotUtils.getActivitiesUrl(serviceUrl, "C", null));

        assertEquals("This address is not a Microsoft Teams service address.", exception.getMessage());
    }

    @Test
    void testRefusedTokenIsReplacedOnce() {
        BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);

        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenReturn("token-1");
        when(botFrameworkTokens.invalidateToken("tenant-1", "app-1", "secret", "token-1")).thenReturn(true);

        Supplier<String> supplier = mock();

        when(supplier.get()).thenThrow(new ProviderException(401, "Unauthorized"))
            .thenReturn("sent");

        assertEquals(
            "sent", MicrosoftTeamsBotUtils.executeWithToken(supplier, CONNECTION_PARAMETERS, botFrameworkTokens));

        verify(supplier, times(2)).get();
    }

    @Test
    void testFreshTokenIsNotReplaced() {
        BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
        ProviderException providerException = new ProviderException(401, "Unauthorized");
        Supplier<String> supplier = mock();

        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenReturn("token-1");
        when(supplier.get()).thenThrow(providerException);

        ProviderException exception = assertThrows(
            ProviderException.class,
            () -> MicrosoftTeamsBotUtils.executeWithToken(supplier, CONNECTION_PARAMETERS, botFrameworkTokens));

        assertEquals(providerException, exception);

        verify(botFrameworkTokens).invalidateToken("tenant-1", "app-1", "secret", "token-1");
        verify(supplier).get();
    }

    @Test
    void testOtherErrorsKeepTheToken() {
        BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
        Supplier<String> supplier = mock();

        when(supplier.get()).thenThrow(new ProviderException(403, "Forbidden"));

        assertThrows(
            ProviderException.class,
            () -> MicrosoftTeamsBotUtils.executeWithToken(supplier, CONNECTION_PARAMETERS, botFrameworkTokens));

        verify(botFrameworkTokens, never()).invalidateToken(any(), any(), any(), any());
    }
}
