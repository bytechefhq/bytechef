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

package com.bytechef.component.microsoft.teams.bot.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.BodyContentType;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockContextSetupExtension.class)
class MicrosoftTeamsBotSendMessageActionTest {

    private static final Parameters CONNECTION_PARAMETERS = MockParametersFactory.create(
        Map.of("tenantId", "tenant-1", "clientId", "app-1", "clientSecret", "secret"));
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);
    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final MockedStatic<BotFrameworkTokens> botFrameworkTokensMockedStatic = mockStatic(
        BotFrameworkTokens.class);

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
    void testMessageIsRepeatedWhenTheTokenIsRefused(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        Map<String, String> responseBody = Map.of("id", "B");

        mockHttp(mockedHttp, mockedExecutor);
        when(mockedExecutor.execute()).thenThrow(new ProviderException(401, "Unauthorized"))
            .thenReturn(mockedResponse);
        when(mockedResponse.getBody()).thenReturn(responseBody);

        Object result = MicrosoftTeamsBotSendMessageAction.perform(
            MockParametersFactory.create(Map.of("serviceUrl", SERVICE_URL, "conversationId", "C", "text", "hello")),
            CONNECTION_PARAMETERS, mockedContext);

        assertEquals(responseBody, result);

        verify(mockedExecutor, times(2)).execute();
        verify(botFrameworkTokens).invalidateToken("tenant-1", "app-1", "secret", "token-1");
    }

    @Test
    void testReplyGoesToTheThread(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        Map<String, String> responseBody = Map.of("id", "B");

        mockHttp(mockedHttp, mockedExecutor);
        when(mockedResponse.getBody()).thenReturn(responseBody);

        Object result = MicrosoftTeamsBotSendMessageAction.perform(
            MockParametersFactory.create(
                Map.of("serviceUrl", SERVICE_URL, "conversationId", "C", "replyToId", "A", "text", "**hello**")),
            CONNECTION_PARAMETERS, mockedContext);

        assertEquals(responseBody, result);
        assertEquals(SERVICE_URL + "v3/conversations/C/activities/A", stringArgumentCaptor.getValue());
        assertEquals(
            Body.of(
                Map.of("type", "message", "textFormat", "extendedmarkdown", "text", "**hello**"),
                BodyContentType.JSON),
            bodyArgumentCaptor.getValue());
        assertNotNull(httpFunctionArgumentCaptor.getValue());

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();

        Configuration configuration = configurationBuilder.build();

        assertFalse(configuration.isFollowRedirect());
        assertFalse(configuration.isFollowAllRedirects());
        assertFalse(configuration.isDisableAuthorization());
    }

    @Test
    void testMessageWithoutReplyToIdGoesToTheConversation(
        ActionContext mockedContext, Executor mockedExecutor, Http mockedHttp) {

        mockHttp(mockedHttp, mockedExecutor);

        MicrosoftTeamsBotSendMessageAction.perform(
            MockParametersFactory.create(
                Map.of(
                    "serviceUrl", SERVICE_URL, "conversationId", "19:abc@thread.tacv2;messageid=1", "text", "hello")),
            CONNECTION_PARAMETERS, mockedContext);

        assertEquals(
            SERVICE_URL + "v3/conversations/19%3Aabc%40thread.tacv2%3Bmessageid%3D1/activities",
            stringArgumentCaptor.getValue());
    }

    @Test
    void testLongTextIsSentInSeveralMessages(
        ActionContext mockedContext, Executor mockedExecutor, Http mockedHttp) {

        mockHttp(mockedHttp, mockedExecutor);

        String firstPart = "a".repeat(30_000);
        String secondPart = "b".repeat(30_000);

        MicrosoftTeamsBotSendMessageAction.perform(
            MockParametersFactory.create(
                Map.of(
                    "serviceUrl", SERVICE_URL, "conversationId", "C", "text", firstPart + "\n\n" + secondPart)),
            CONNECTION_PARAMETERS, mockedContext);

        List<Body> bodies = bodyArgumentCaptor.getAllValues();

        assertEquals(
            List.of(
                Body.of(
                    Map.of("type", "message", "textFormat", "extendedmarkdown", "text", firstPart),
                    BodyContentType.JSON),
                Body.of(
                    Map.of("type", "message", "textFormat", "extendedmarkdown", "text", secondPart),
                    BodyContentType.JSON)),
            bodies);
    }

    @Test
    void testUnknownServiceAddressIsRefused(ActionContext mockedContext) {
        Parameters parameters = MockParametersFactory.create(
            Map.of("serviceUrl", "https://evil.example/", "conversationId", "C", "text", "hello"));

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> MicrosoftTeamsBotSendMessageAction.perform(parameters, CONNECTION_PARAMETERS, mockedContext));

        assertEquals("This address is not a Microsoft Teams service address.", exception.getMessage());

        verify(mockedContext, never()).http(any());
    }

    private void mockHttp(Http mockedHttp, Executor mockedExecutor) {
        when(mockedHttp.post(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
    }
}
