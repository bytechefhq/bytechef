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

package com.bytechef.component.rocketchat.trigger;

import static com.bytechef.component.rocketchat.constant.RocketchatConstants.ID;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.NAME;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.USERNAME;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.X_USER_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.AgentRequestDefinition;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.BodyContentType;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Marija Horvat
 */
@ExtendWith(MockContextSetupExtension.class)
class RocketchatNewMessageTriggerTest {

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);
    private final WebhookBody mockedWebhookBody = mock(WebhookBody.class);
    private final Parameters mockedParameters = MockParametersFactory.create(Map.of(ID, "id"));

    @Test
    void testWebhookEnable(
        TriggerContext mockedTriggerContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        String webhookUrl = "testWebhookUrl";

        when(mockedHttp.post(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(Map.of("integration", Map.of("_id", "123")));

        WebhookEnableOutput webhookEnableOutput = RocketchatNewMessageTrigger.webhookEnable(
            null, null, webhookUrl, null, mockedTriggerContext);

        WebhookEnableOutput expectedWebhookEnableOutput = new WebhookEnableOutput(Map.of(ID, "123"), null);

        assertEquals(expectedWebhookEnableOutput, webhookEnableOutput);
        assertNotNull(httpFunctionArgumentCaptor.getValue());

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();
        Configuration configuration = configurationBuilder.build();

        assertEquals(ResponseType.JSON, configuration.getResponseType());
        assertEquals("/integrations.create", stringArgumentCaptor.getValue());
        assertEquals(
            Body.of(
                Map.of(
                    "type", "webhook-outgoing",
                    USERNAME, "rocket.cat",
                    "channel", "all_public_channels, all_private_groups, all_direct_messages",
                    "event", "sendMessage",
                    "urls", List.of(webhookUrl),
                    "enabled", true,
                    NAME, "Message Sent Trigger",
                    "scriptEnabled", false),
                BodyContentType.JSON),
            bodyArgumentCaptor.getValue());
    }

    @Test
    void testWebhookDisable(
        TriggerContext mockedTriggerContext, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor) {

        when(mockedHttp.post(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);

        RocketchatNewMessageTrigger.webhookDisable(
            null, null, mockedParameters, null, mockedTriggerContext);

        assertNotNull(httpFunctionArgumentCaptor.getValue());
        assertEquals("/integrations.remove", stringArgumentCaptor.getValue());
        assertEquals(
            Body.of(Map.of("integrationId", "id", "type", "webhook-outgoing"), BodyContentType.JSON),
            bodyArgumentCaptor.getValue());
    }

    @Test
    void testWebhookRequest() {
        Map<String, Object> content = getOutgoingWebhookPayload("u-human", false);

        assertEquals(content, webhookRequest(content));
    }

    @Test
    void testWebhookRequestDeclinesMessagePostedByTheConnectionUser() {
        assertEquals(List.of(), webhookRequest(getOutgoingWebhookPayload("u-connection", false)));
    }

    @Test
    void testWebhookRequestDeclinesBotMessage() {
        assertEquals(List.of(), webhookRequest(getOutgoingWebhookPayload("u-other-bot", Map.of("i", "bot-id"))));
    }

    @Test
    void testDeclaredPathsResolveAgainstARealOutgoingWebhookPayload() {
        Map<?, ?> output = assertInstanceOf(
            Map.class, webhookRequest(getOutgoingWebhookPayload("u-human", false)));

        AgentRequestDefinition agentRequestDefinition = RocketchatNewMessageTrigger.TRIGGER_DEFINITION
            .getAgentRequestDefinition()
            .orElseThrow();

        assertEquals("GENERAL", output.get(agentRequestDefinition.getConversationIdPath()));
        assertEquals("Where is my order?", output.get(agentRequestDefinition.getMessagePath()));
    }

    @SuppressWarnings("unchecked")
    private Object webhookRequest(Map<String, Object> content) {
        when(mockedWebhookBody.getContent(any(TypeReference.class)))
            .thenReturn(content);

        return RocketchatNewMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of(X_USER_ID, "u-connection")),
            null, null, mockedWebhookBody,
            null, null, null);
    }

    private static Map<String, Object> getOutgoingWebhookPayload(String userId, Object bot) {
        return Map.of(
            "token", "webhook-token", "bot", bot, "channel_id", "GENERAL", "channel_name", "general",
            "message_id", "msg-1", "timestamp", "2026-12-12T10:00:00.000Z", "user_id", userId, "user_name", "ana",
            "text", "Where is my order?", "siteUrl", "https://acme.rocket.chat");
    }
}
