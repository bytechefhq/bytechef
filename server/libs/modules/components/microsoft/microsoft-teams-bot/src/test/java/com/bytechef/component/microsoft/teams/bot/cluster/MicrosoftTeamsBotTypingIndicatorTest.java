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

package com.bytechef.component.microsoft.teams.bot.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotTypingIndicatorTest {

    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final MockedStatic<BotFrameworkTokens> botFrameworkTokensMockedStatic = mockStatic(
        BotFrameworkTokens.class);
    private final ClusterElementContext context = mock(ClusterElementContext.class);
    private final Parameters connectionParameters = MockParametersFactory.create(
        Map.of("tenantId", "tenant-1", "clientId", "app-1", "clientSecret", "secret"));
    private final TypingIndicatorFunction typingIndicatorFunction =
        MicrosoftTeamsBotTypingIndicator.CLUSTER_ELEMENT_DEFINITION.getElement();

    @BeforeEach
    void beforeEach() {
        botFrameworkTokensMockedStatic.when(BotFrameworkTokens::getInstance)
            .thenReturn(botFrameworkTokens);

        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenReturn("token-1");
        when(botFrameworkTokens.invalidateToken("tenant-1", "app-1", "secret", "token-1")).thenReturn(true);
    }

    @AfterEach
    void afterEach() {
        botFrameworkTokensMockedStatic.close();
    }

    @Test
    void testApply() throws Exception {
        Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
        Http http = mock(Http.class);

        when(context.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.post(anyString())).thenReturn(executor);

        Duration refreshInterval = typingIndicatorFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "conversationId", "19:abc@thread.tacv2;messageid=1", "threadId",
                    "https://smba.trafficmanager.net/emea/")),
            connectionParameters, context);

        assertEquals(Duration.ofSeconds(4), refreshInterval);

        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor).body(bodyArgumentCaptor.capture());
        verify(http).post(
            "https://smba.trafficmanager.net/emea/v3/conversations/" +
                "19%3Aabc%40thread.tacv2%3Bmessageid%3D1/activities");

        Http.Body body = bodyArgumentCaptor.getValue();

        assertEquals(Map.of("type", "typing"), body.getContent());
    }

    @Test
    void testIndicatorIsRepeatedWhenTheTokenIsRefused() throws Exception {
        Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);

        when(context.http(any())).thenReturn(executor);
        when(executor.execute()).thenThrow(new ProviderException(401, "Unauthorized"))
            .thenReturn(mock(Http.Response.class));

        Duration refreshInterval = typingIndicatorFunction.apply(
            MockParametersFactory.create(
                Map.of("conversationId", "C", "threadId", "https://smba.trafficmanager.net/emea/")),
            connectionParameters, context);

        assertEquals(Duration.ofSeconds(4), refreshInterval);

        verify(executor, times(2)).execute();
        verify(botFrameworkTokens).invalidateToken("tenant-1", "app-1", "secret", "token-1");
    }

    @Test
    void testUnknownServiceAddressIsRefused() {
        Parameters parameters = MockParametersFactory.create(
            Map.of("conversationId", "C", "threadId", "https://evil.example/"));

        assertThrows(
            IllegalArgumentException.class,
            () -> typingIndicatorFunction.apply(parameters, connectionParameters, context));

        verify(context, never()).http(any());
    }
}
