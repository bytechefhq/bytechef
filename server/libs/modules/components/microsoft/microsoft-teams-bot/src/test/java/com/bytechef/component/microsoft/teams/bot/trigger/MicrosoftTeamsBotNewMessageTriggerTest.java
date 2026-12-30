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

package com.bytechef.component.microsoft.teams.bot.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.AgentRequestDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateFunction;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateWithConnectionFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Invalid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.NotEndorsed;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Verification;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotNewMessageTriggerTest {

    private static final String AUTHORIZATION = "Bearer token";
    private static final String BOT_ID = "28:app-1";
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";

    private final BotFrameworkTokenVerifier botFrameworkTokenVerifier = mock(BotFrameworkTokenVerifier.class);
    private final Parameters connectionParameters = MockParametersFactory.create(Map.of("clientId", "app-1"));

    @Test
    void testValidRequestStartsTheAgent() {
        Map<String, Object> activity = createActivity("hello");

        mockVerification(new Valid("app-1", SERVICE_URL));

        assertEquals(WebhookValidateResponse.ok(), validate(activity));
        assertEquals(
            List.of(
                Map.of(
                    "conversationId", "19:abc@thread.tacv2;messageid=1", "message", "hello", "attachments", List.of(),
                    "serviceUrl", SERVICE_URL, "activityId", "A", "fromId", "29:ana", "fromAadObjectId", "aad-1",
                    "fromName", "Ana",
                    "conversationType", "channel", "channelId", "19:abc@thread.tacv2")),
            request(activity));
    }

    @Test
    void testTheSenderIsThePersonOfTheConversation() {
        AgentRequestDefinition agentRequestDefinition = MicrosoftTeamsBotNewMessageTrigger.TRIGGER_DEFINITION
            .getAgentRequestDefinition()
            .orElseThrow();

        assertEquals(Optional.of("fromId"), agentRequestDefinition.getPersonIdPath());
        assertEquals(Optional.of("serviceUrl"), agentRequestDefinition.getThreadIdPath());
    }

    @Test
    void testQuoteMarkerIsStripped() {
        assertEquals("hello", getMessage(createActivity("<quoted messageId=\"1\"/> hello")));
    }

    @Test
    void testMentionIsStripped() {
        Map<String, Object> activity = createActivity("<at>Bot</at> hello");

        activity.put("entities", List.of(createMention(BOT_ID, "Bot", "<at>Bot</at>")));

        assertEquals("hello", getMessage(activity));
    }

    @Test
    void testOnlyTheMentionOfThisBotIsStripped() {
        Map<String, Object> activity = createActivity("<at>Bot</at> ask <at>Ana Doe</at>&nbsp;about a &lt; b &amp; c");

        activity.put(
            "entities",
            List.of(
                createMention(BOT_ID, "Bot", "<at>Bot</at>"), createMention("29:ana", "Ana Doe", "<at>Ana Doe</at>")));

        assertEquals("ask Ana Doe about a < b & c", getMessage(activity));
    }

    @Test
    void testTypedMentionMarkupStaysText() {
        assertEquals("<at>Bot</at> hello", getMessage(createActivity("&lt;at&gt;Bot&lt;/at&gt; hello")));
    }

    @Test
    void testMentionWhoseEntityTextDiffersIsStripped() {
        Map<String, Object> activity = createActivity("<at>Bot</at> hello");

        activity.put("entities", List.of(createMention(BOT_ID, "Bot", "<at>@Bot</at>")));

        assertEquals("hello", getMessage(activity));
    }

    @Test
    void testMentionOfANameWithEscapedCharactersIsStripped() {
        Map<String, Object> activity = createActivity("<at>R&amp;D Bot</at> ask <at>R&amp;D Team</at>");

        activity.put(
            "entities",
            List.of(
                createMention(BOT_ID, "R&D Bot", "<at>R&D Bot</at>"),
                createMention("29:team", "R&D Team", "<at>R&D Team</at>")));

        assertEquals("ask R&D Team", getMessage(activity));
    }

    @Test
    void testMessageOutsideAChannelHasNoChannelId() {
        Map<String, Object> activity = createActivity("hello");

        activity.put("channelData", Map.of("tenant", Map.of("id", "tenant-1")));

        List<Map<String, Object>> requests = request(activity);

        Map<String, Object> request = requests.getFirst();

        assertEquals("", request.get("channelId"));
    }

    @Test
    void testManyOpenMentionTagsAreReadQuickly() {
        String text = "<at ".repeat(25_000);

        assertEquals(text.strip(), getMessage(createActivity(text)));
    }

    @Test
    void testWrongAudienceIs401() {
        mockVerification(new Valid("app-2", SERVICE_URL));

        assertEquals(WebhookValidateResponse.unauthorized(), validate(createActivity("hello")));
    }

    @Test
    void testAudienceIsComparedWithoutCase() {
        mockVerification(new Valid("APP-1", SERVICE_URL));

        assertEquals(WebhookValidateResponse.ok(), validate(createActivity("hello")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "The token or its signature is not valid", "The issuer is not the Bot Framework",
        "The token is expired or not valid yet",
        "The service URL of the token is not the service URL of the activity"
    })
    void testEachFailedCheckIs401(String reason) {
        mockVerification(new Invalid(reason));

        assertEquals(WebhookValidateResponse.unauthorized(), validate(createActivity("hello")));
    }

    @Test
    void testKeyNotEndorsedIs403() {
        mockVerification(new NotEndorsed("The signing key is not endorsed for Teams"));

        assertEquals(new WebhookValidateResponse(403), validate(createActivity("hello")));
    }

    @Test
    void testCardAnswerIsNotAMessage() {
        Map<String, Object> activity = createActivity("hello");

        activity.put("type", "invoke");

        mockVerification(new Valid("app-1", SERVICE_URL));

        assertEquals(WebhookValidateResponse.ignore(), validate(activity));
        assertEquals(List.of(), request(activity));
    }

    @Test
    void testOtherActivityIsCheckedBeforeItIsIgnored() {
        Map<String, Object> activity = createActivity("hello");

        activity.put("type", "invoke");

        mockVerification(new Invalid("The token or its signature is not valid"));

        assertEquals(WebhookValidateResponse.unauthorized(), validate(activity));
    }

    @Test
    void testTheCheckedValuesAreThoseOfTheActivity() {
        mockVerification(new Valid("app-1", SERVICE_URL));

        validate(createActivity("hello"));

        verify(botFrameworkTokenVerifier).verify(AUTHORIZATION, SERVICE_URL, "msteams");
    }

    @Test
    void testMissingConnectionIs401() {
        mockVerification(new Valid("app-1", SERVICE_URL));

        Map<String, List<String>> headers = Map.of("Authorization", List.of(AUTHORIZATION));
        WebhookBody webhookBody = createWebhookBody(createActivity("hello"));

        assertEquals(WebhookValidateResponse.unauthorized(), validate(null, headers, webhookBody));
        assertEquals(
            WebhookValidateResponse.unauthorized(),
            validate(MockParametersFactory.create(Map.of()), headers, webhookBody));
        assertEquals(
            WebhookValidateResponse.unauthorized(),
            validate(MockParametersFactory.create(Map.of("clientId", " ")), headers, webhookBody));
    }

    @Test
    void testAuthorizationHeaderNameIsCaseInsensitive() {
        mockVerification(new Valid("app-1", SERVICE_URL));

        assertEquals(
            WebhookValidateResponse.ok(),
            validate(
                connectionParameters, Map.of("authorization", List.of(AUTHORIZATION)),
                createWebhookBody(createActivity("hello"))));
    }

    @Test
    void testNotExactlyOneAuthorizationValueIs401() {
        mockVerification(new Valid("app-1", SERVICE_URL));

        WebhookBody webhookBody = createWebhookBody(createActivity("hello"));

        assertEquals(
            WebhookValidateResponse.unauthorized(), validate(connectionParameters, Map.of(), webhookBody));
        assertEquals(
            WebhookValidateResponse.unauthorized(),
            validate(connectionParameters, Map.of("Authorization", List.of(AUTHORIZATION, "Bearer x")), webhookBody));
        assertEquals(
            WebhookValidateResponse.unauthorized(),
            validate(
                connectionParameters,
                Map.of("Authorization", List.of(AUTHORIZATION), "authorization", List.of("Bearer x")), webhookBody));

        verify(botFrameworkTokenVerifier, never()).verify(any(), any(), any());
    }

    @Test
    void testTriggerDefinitionValidatesRequests() throws Exception {
        Optional<WebhookValidateFunction> webhookValidateFunctionOptional =
            MicrosoftTeamsBotNewMessageTrigger.TRIGGER_DEFINITION.getWebhookValidate();

        WebhookValidateWithConnectionFunction webhookValidateFunction = assertInstanceOf(
            WebhookValidateWithConnectionFunction.class, webhookValidateFunctionOptional.orElseThrow());

        HttpHeaders httpHeaders = mock(HttpHeaders.class);

        when(httpHeaders.toMap()).thenReturn(Map.of());

        WebhookValidateResponse webhookValidateResponse = webhookValidateFunction.apply(
            MockParametersFactory.create(Map.of()), connectionParameters, httpHeaders, null,
            createWebhookBody(createActivity("hello")), WebhookMethod.POST, null);

        assertEquals(WebhookValidateResponse.unauthorized(), webhookValidateResponse);
    }

    @Test
    void testRequestWithoutAnActivityNeverStartsTheAgent() {
        mockVerification(new NotEndorsed("The activity is not from Teams"));

        Map<String, List<String>> headers = Map.of("Authorization", List.of(AUTHORIZATION));

        assertEquals(new WebhookValidateResponse(403), validate(connectionParameters, headers, null));
        assertEquals(
            new WebhookValidateResponse(403), validate(connectionParameters, headers, createWebhookBody("text")));
        assertEquals(List.of(), request("text"));
    }

    @Test
    void testMessageFromABotNeverStartsTheAgent() {
        Map<String, Object> ownActivity = createActivity("hello");

        ownActivity.put("from", Map.of("id", BOT_ID));

        Map<String, Object> otherBotActivity = createActivity("hello");

        otherBotActivity.put("from", Map.of("id", "28:app-9"));

        Map<String, Object> botRoleActivity = createActivity("hello");

        botRoleActivity.put("from", Map.of("id", "29:x", "role", "bot"));

        Map<String, Object> anonymousActivity = createActivity("hello");

        anonymousActivity.remove("from");

        assertEquals(List.of(), request(ownActivity));
        assertEquals(List.of(), request(otherBotActivity));
        assertEquals(List.of(), request(botRoleActivity));
        assertEquals(List.of(), request(anonymousActivity));
    }

    @Test
    void testMessageWithoutConversationOrTextNeverStartsTheAgent() {
        Map<String, Object> conversationActivity = createActivity("hello");

        conversationActivity.put("conversation", Map.of("conversationType", "channel"));

        Map<String, Object> mentionActivity = createActivity("<at>Bot</at>&nbsp;");

        mentionActivity.put("entities", List.of(createMention(BOT_ID, "Bot", "<at>Bot</at>")));

        Map<String, Object> textActivity = createActivity("hello");

        textActivity.remove("text");

        assertEquals(List.of(), request(conversationActivity));
        assertEquals(List.of(), request(mentionActivity));
        assertEquals(List.of(), request(textActivity));
    }

    @Test
    void testMissingAadObjectIdIsEmpty() {
        Map<String, Object> activity = createActivity("hello");

        activity.put("from", Map.of("id", "29:ana"));

        List<Map<String, Object>> requests = request(activity);

        Map<String, Object> request = requests.getFirst();

        assertEquals("", request.get("fromAadObjectId"));
        assertEquals("", request.get("fromName"));
    }

    private static Map<String, Object> createActivity(String text) {
        Map<String, Object> activity = new HashMap<>();

        activity.put("type", "message");
        activity.put("id", "A");
        activity.put("channelId", "msteams");
        activity.put("serviceUrl", SERVICE_URL);
        activity.put("text", text);
        activity.put("from", Map.of("id", "29:ana", "name", "Ana", "aadObjectId", "aad-1"));
        activity.put("recipient", Map.of("id", BOT_ID, "name", "Bot"));
        activity.put(
            "conversation", Map.of("id", "19:abc@thread.tacv2;messageid=1", "conversationType", "channel"));

        activity.put("channelData", Map.of("channel", Map.of("id", "19:abc@thread.tacv2")));

        return activity;
    }

    private static Map<String, Object> createMention(String id, String name, String text) {
        return Map.of("type", "mention", "mentioned", Map.of("id", id, "name", name), "text", text);
    }

    private static WebhookBody createWebhookBody(Object content) {
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent()).thenReturn(content);

        return webhookBody;
    }

    private static Object getMessage(Map<String, Object> activity) {
        List<Map<String, Object>> requests = request(activity);

        Map<String, Object> request = requests.getFirst();

        return request.get("message");
    }

    private void mockVerification(Verification verification) {
        when(botFrameworkTokenVerifier.verify(any(), any(), any())).thenReturn(verification);
    }

    private static List<Map<String, Object>> request(Object content) {
        return MicrosoftTeamsBotNewMessageTrigger.webhookRequest(
            null, null, null, null, createWebhookBody(content), WebhookMethod.POST, null, null);
    }

    private WebhookValidateResponse validate(Map<String, Object> activity) {
        return validate(
            connectionParameters, Map.of("Authorization", List.of(AUTHORIZATION)), createWebhookBody(activity));
    }

    private WebhookValidateResponse validate(
        Parameters connectionParameters, Map<String, List<String>> headers, WebhookBody webhookBody) {

        HttpHeaders httpHeaders = mock(HttpHeaders.class);

        when(httpHeaders.toMap()).thenReturn(headers);

        return MicrosoftTeamsBotNewMessageTrigger.webhookValidate(
            connectionParameters, httpHeaders, webhookBody, botFrameworkTokenVerifier);
    }
}
