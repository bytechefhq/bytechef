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

package com.bytechef.component.whatsapp.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.AgentReplyDefinition;
import com.bytechef.component.definition.AgentRequestDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.OutputDefinition;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerContext.Data;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.whatsapp.WhatsAppComponentHandler;
import com.bytechef.component.whatsapp.action.WhatsAppSendMessageAction;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.definition.BaseProperty;
import com.bytechef.definition.BaseProperty.BaseObjectProperty;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WhatsAppNewIncomingMessageTriggerAgentChannelTest {

    private static final String MESSAGES = "messages";
    private static final String PHONE_NUMBER_ID = "106540352242922";

    private static final TriggerDefinition TRIGGER_DEFINITION = WhatsAppNewIncomingMessageTrigger.TRIGGER_DEFINITION;

    private final Map<String, Object> accountData = new HashMap<>();
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Http http = mock(Http.class);
    private final TriggerContext triggerContext = mock(TriggerContext.class);

    @BeforeEach
    void beforeEach() {
        Data data = mock(Data.class);

        when(triggerContext.data(any())).thenAnswer(invocation -> {
            ContextFunction<Data, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(data);
        });
        when(triggerContext.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(data.fetch(eq(Data.Scope.ACCOUNT), anyString())).thenAnswer(
            invocation -> Optional.ofNullable(accountData.get(invocation.getArgument(1, String.class))));
        when(data.put(eq(Data.Scope.ACCOUNT), anyString(), any())).thenAnswer(invocation -> {
            accountData.put(invocation.getArgument(1), invocation.getArgument(2));

            return null;
        });
        when(http.get(anyString())).thenReturn(executor);
    }

    @Test
    void testRequestPathsAddressTheFlattenedOutput() {
        AgentRequestDefinition agentRequestDefinition = getAgentRequestDefinition();

        assertEquals("conversationId", agentRequestDefinition.getConversationIdPath());
        assertEquals("message", agentRequestDefinition.getMessagePath());
        assertEquals(Optional.of("attachments"), agentRequestDefinition.getAttachmentsPath());
        assertEquals(Optional.of("conversationId"), agentRequestDefinition.getPersonIdPath());
        assertTrue(
            agentRequestDefinition.getUnverifiedPathsReason()
                .isEmpty(),
            "the flat paths are validated against the declared output schema");

        for (String path : List.of(
            agentRequestDefinition.getConversationIdPath(), agentRequestDefinition.getMessagePath())) {

            assertTrue(resolvePath(path).isPresent(), "path '%s' must be declared by the output".formatted(path));
        }
    }

    @Test
    void testDeclaredPathsResolveAgainstARealMetaMessagePayload() {
        Map<String, Object> message = Map.of(
            "from", "385915555555", "id", "wamid.HBgLMzg1OTE1NTU1NTU1FQIAEhgg", "timestamp", "1765540000",
            "type", "text", "text", Map.of("body", "Hi, where is my order?"));

        List<?> requests = webhookRequest(getPayload(Map.of(MESSAGES, List.of(message))));

        assertEquals(1, requests.size());

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());
        AgentRequestDefinition agentRequestDefinition = getAgentRequestDefinition();

        assertEquals("385915555555", request.get(agentRequestDefinition.getConversationIdPath()));
        assertEquals("Hi, where is my order?", request.get(agentRequestDefinition.getMessagePath()));
        assertEquals(
            List.of(), request.get(
                agentRequestDefinition.getAttachmentsPath()
                    .orElseThrow()));
    }

    @Test
    void testStatusesAndReactionsDoNotFire() {
        Map<String, Object> statusValue = Map.of(
            "statuses", List.of(
                Map.of(
                    "id", "wamid.1", "status", "failed", "recipient_id", "385915555555", "errors",
                    List.of(Map.of("code", 131047)))));
        Map<String, Object> reactionValue = Map.of(
            MESSAGES, List.of(
                Map.of("from", "385915555555", "type", "reaction", "reaction", Map.of("emoji", "x"))));

        assertEquals(List.of(), webhookRequest(getPayload(statusValue)));
        assertEquals(List.of(), webhookRequest(getPayload(reactionValue)));
    }

    @Test
    void testMediaFiresWithTheCaptionOrAPlaceholder() {
        assertEquals("Look", getMessage("image", Map.of("caption", "Look")));
        assertEquals("[image]", getMessage("image", Map.of("mime_type", "image/jpeg")));
        assertEquals("[document: a.pdf]", getMessage("document", Map.of("filename", "a.pdf")));
        assertEquals("[audio]", getMessage("audio", Map.of("voice", true)));
    }

    @Test
    void testButtonAndListRepliesFireWithTheirTitle() {
        assertEquals("Yes", getMessage("button", Map.of("payload", "yes", "text", "Yes")));
        assertEquals(
            "Large",
            getMessage(
                "interactive", Map.of("type", "list_reply", "list_reply", Map.of("id", "size-l", "title", "Large"))));
    }

    @Test
    void testAttachmentIsDownloadedFromMeta() {
        FileEntry fileEntry = mock(FileEntry.class);

        Http.Response mediaResponse = mock(Http.Response.class);
        Http.Response fileResponse = mock(Http.Response.class);

        when(mediaResponse.getBody(any(TypeReference.class))).thenReturn(
            Map.of("url", "https://lookaside.fbsbx.com/whatsapp_business/attachments/?mid=1", "file_size", 10));
        when(fileResponse.getStatusCode()).thenReturn(200);
        when(fileResponse.getBody(FileEntry.class)).thenReturn(fileEntry);
        when(executor.execute()).thenReturn(mediaResponse, fileResponse);

        List<?> requests = webhookRequest(
            getPayload(
                Map.of(
                    MESSAGES, List.of(
                        Map.of(
                            "from", "385915555555", "type", "image", "image",
                            Map.of("id", "media-1", "mime_type", "image/jpeg"))))));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals(List.of(fileEntry), request.get("attachments"));
        verify(http).get("/media-1");
        verify(http).get("https://lookaside.fbsbx.com/whatsapp_business/attachments/?mid=1");
    }

    @Test
    void testARedeliveredMessageFiresOnce() {
        Map<String, Object> message = Map.of(
            "from", "385915555555", "id", "wamid.1", "timestamp", "1765540000", "type", "text", "text",
            Map.of("body", "Hi"));
        Map<String, Object> payload = getPayload(Map.of(MESSAGES, List.of(message)));

        assertEquals(1, webhookRequest(payload).size());
        assertEquals(List.of(), webhookRequest(payload));

        Map<?, ?> conversation = assertInstanceOf(
            Map.class, accountData.get("conversation:" + PHONE_NUMBER_ID + ":385915555555"));

        assertEquals(1765540000L, conversation.get("lastMessageAt"));
    }

    @Test
    void testMessagesToAnotherPhoneNumberDoNotFire() {
        Map<String, Object> payload = getPayload(Map.of(MESSAGES, List.of(getTextMessage("385915555555"))));

        assertEquals(List.of(), webhookRequest(payload, Map.of(), "another-number"));
    }

    @Test
    void testSenderNumberLimitsWhoseMessagesFire() {
        Map<String, Object> payload = getPayload(
            Map.of(MESSAGES, List.of(getTextMessage("385915555555"), getTextMessage("385910000000"))));

        assertEquals(2, webhookRequest(payload, Map.of("senderNumber", " ")).size());

        List<?> requests = webhookRequest(payload, Map.of("senderNumber", "+385 91 555 5555"));

        assertEquals(1, requests.size());

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals("385915555555", request.get("conversationId"));
    }

    @Test
    void testAPersonWithoutAPhoneNumberFiresWithTheirUserId() {
        Map<String, Object> message = Map.of(
            "from_user_id", "US.13491208655302741918", "id", "wamid.1", "timestamp", "1765540000", "type", "text",
            "text", Map.of("body", "Hi"));

        Map<String, Object> payload = getPayload(Map.of(MESSAGES, List.of(message)));

        List<?> requests = webhookRequest(payload);

        assertEquals(1, requests.size());

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals("US.13491208655302741918", request.get("conversationId"));
        assertTrue(accountData.containsKey("conversation:" + PHONE_NUMBER_ID + ":US.13491208655302741918"));
    }

    @Test
    void testThePhoneNumberIsUsedWhenBothIdsAreSent() {
        Map<String, Object> message = Map.of(
            "from", "385915555555", "from_user_id", "HR.13491208655302741918", "type", "text", "text",
            Map.of("body", "Hi"));

        Map<?, ?> request = assertInstanceOf(
            Map.class, webhookRequest(getPayload(Map.of(MESSAGES, List.of(message)))).getFirst());

        assertEquals("385915555555", request.get("conversationId"));
    }

    @Test
    void testSenderNumberCanBeAUserId() {
        Map<String, Object> payload = getPayload(
            Map.of(
                MESSAGES, List.of(
                    Map.of("from_user_id", "HR.385915555555", "type", "text", "text", Map.of("body", "Hi")),
                    Map.of(
                        "from", "385910000000", "from_user_id", "HR.1", "type", "text", "text",
                        Map.of("body", "Hi")))));

        assertEquals(1, webhookRequest(payload, Map.of("senderNumber", "HR.385915555555")).size());
        assertEquals(1, webhookRequest(payload, Map.of("senderNumber", "HR.1")).size());
        assertEquals(List.of(), webhookRequest(payload, Map.of("senderNumber", "+385 91 555 5555")));
    }

    @Test
    void testApprovalButtonRepliesDoNotFire() {
        Map<String, Object> value = Map.of(
            MESSAGES, List.of(
                Map.of(
                    "from", "385915555555", "type", "interactive", "interactive",
                    Map.of("type", "button_reply", "button_reply", Map.of("id", "a:resume", "title", "Approve")))));

        assertEquals(List.of(), webhookRequest(getPayload(value)));
    }

    @Test
    void testRepliesToQuestionsDoNotFire() {
        for (String type : List.of("button_reply", "list_reply")) {
            Map<String, Object> value = Map.of(
                MESSAGES, List.of(
                    Map.of(
                        "from", "385915555555", "type", "interactive", "interactive",
                        Map.of("type", type, type, Map.of("id", "p0.1:short-id", "title", "Rome")))));

            assertEquals(List.of(), webhookRequest(getPayload(value)));
        }
    }

    @Test
    void testVerificationRequestDoesNotFire() {
        assertEquals(
            List.of(),
            WhatsAppNewIncomingMessageTrigger.webhookRequest(null, null, null, null, null, null, null, null));
    }

    @Test
    void testSenderNumberIsOptionalConfiguration() {
        Set<String> triggerPropertyNames = TRIGGER_DEFINITION.getProperties()
            .stream()
            .map(BaseProperty::getName)
            .collect(Collectors.toSet());

        assertTrue(triggerPropertyNames.contains("senderNumber"));
        assertTrue(
            TRIGGER_DEFINITION.getProperties()
                .stream()
                .noneMatch(property -> Boolean.TRUE.equals(property.getRequired())),
            "an agent channel answers everyone unless a sender number is set");

        AgentReplyDefinition agentReplyDefinition = getAgentReplyDefinition();

        assertEquals(
            Map.of(
                "fallbackTemplateName", "fallbackTemplateName", "fallbackTemplateLanguage",
                "fallbackTemplateLanguage"),
            agentReplyDefinition.getChannelParameters());
    }

    @Test
    void testReplyPropertiesAreDeclaredBySendMessage() {
        AgentReplyDefinition agentReplyDefinition = getAgentReplyDefinition();

        assertEquals(
            "to", agentReplyDefinition.getConversationIdProperty()
                .orElseThrow(
                    () -> new AssertionError(
                        "the reply must be addressed: a WhatsApp message goes to a phone number, it is not a response "
                            + "down an open request")));
        assertEquals("body", agentReplyDefinition.getMessageProperty());
        assertTrue(
            agentReplyDefinition.getAttachmentsProperty()
                .isEmpty(),
            "sendMessage declares no attachments property, matching the unbound request half");

        Set<String> propertyNames = WhatsAppSendMessageAction.ACTION_DEFINITION.getProperties()
            .stream()
            .map(BaseProperty::getName)
            .collect(Collectors.toSet());

        assertTrue(propertyNames.contains("to"), "the reply's conversationId property must really be declared");
        assertTrue(propertyNames.contains("body"), "the reply's message property must really be declared");
    }

    @Test
    void testChannelPairsTheTriggerAndTheReplyActionUnderTheStoredKey() {
        AgentChannelDefinition agentChannelDefinition = getAgentChannelDefinition();

        assertEquals(
            "whatsapp", agentChannelDefinition.getName(),
            "the stored channel key is lowercase, unlike the component's own name 'whatsApp'; it must not drift");
        assertEquals(Optional.of("WhatsApp"), agentChannelDefinition.getTitle());
        assertEquals(
            Optional.of("whatsApp"), agentChannelDefinition.getApprovalChannelName(),
            "approvals reach the user through the component's own whatsApp approval channel element, whose name keeps "
                + "the capital A");

        TriggerDefinition triggerDefinition = agentChannelDefinition.getTrigger();

        assertEquals(
            "messageReceived", triggerDefinition.getName(),
            "the registered trigger is 'messageReceived' despite the class being named after an incoming message");

        ActionDefinition actionDefinition = agentChannelDefinition.getReplyAction()
            .orElseThrow();

        assertEquals("sendMessage", actionDefinition.getName());

        assertTrue(
            agentChannelDefinition.getTriggerParameters()
                .isEmpty(),
            "no trigger parameter is fixed for this channel");
    }

    private static AgentChannelDefinition getAgentChannelDefinition() {
        WhatsAppComponentHandler whatsAppComponentHandler = new WhatsAppComponentHandler();

        ComponentDefinition componentDefinition = whatsAppComponentHandler.getDefinition();

        List<AgentChannelDefinition> agentChannelDefinitions = componentDefinition.getAgentChannels();

        assertEquals(1, agentChannelDefinitions.size(), "the whatsApp component declares exactly one agent channel");

        return agentChannelDefinitions.getFirst();
    }

    private static AgentReplyDefinition getAgentReplyDefinition() {
        return WhatsAppSendMessageAction.ACTION_DEFINITION.getAgentReplyDefinition()
            .orElseThrow(() -> new AssertionError("the reply action must declare an agentReply descriptor"));
    }

    private static AgentRequestDefinition getAgentRequestDefinition() {
        return TRIGGER_DEFINITION.getAgentRequestDefinition()
            .orElseThrow(() -> new AssertionError("the trigger must declare an agentRequest descriptor"));
    }

    private static Map<String, Object> getTextMessage(String from) {
        return Map.of("from", from, "type", "text", "text", Map.of("body", "Hi"));
    }

    private static Map<String, Object> getPayload(Map<String, Object> value) {
        return Map.of(
            "object", "whatsapp_business_account",
            "entry", List.of(
                Map.of(
                    "id", "102290129340398",
                    "changes", List.of(
                        Map.of(
                            "field", "messages",
                            "value", withMetadata(value))))));
    }

    private static Map<String, Object> withMetadata(Map<String, Object> value) {
        Map<String, Object> valueWithMetadata = new HashMap<>(value);

        valueWithMetadata.put("messaging_product", "whatsapp");
        valueWithMetadata.put(
            "metadata", Map.of("display_phone_number", "15550783881", "phone_number_id", PHONE_NUMBER_ID));

        return valueWithMetadata;
    }

    private List<?> webhookRequest(Map<String, Object> payload) {
        return webhookRequest(payload, Map.of());
    }

    private List<?> webhookRequest(Map<String, Object> payload, Map<String, Object> inputParameters) {
        return webhookRequest(payload, inputParameters, PHONE_NUMBER_ID);
    }

    @SuppressWarnings("unchecked")
    private List<?> webhookRequest(
        Map<String, Object> payload, Map<String, Object> inputParameters, String phoneNumberId) {

        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(payload);

        Object result = WhatsAppNewIncomingMessageTrigger.webhookRequest(
            MockParametersFactory.create(inputParameters),
            MockParametersFactory.create(Map.of("phoneNumberId", phoneNumberId)), null, null, webhookBody, null, null,
            triggerContext);

        return assertInstanceOf(List.class, result);
    }

    private Object getMessage(String type, Map<String, Object> content) {
        List<?> requests = webhookRequest(
            getPayload(
                Map.of(MESSAGES, List.of(Map.of("from", "385915555555", "type", type, type, content)))));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        return request.get("message");
    }

    private static Optional<BaseProperty> resolvePath(String path) {
        BaseProperty currentProperty = TRIGGER_DEFINITION.getOutputDefinition()
            .flatMap(OutputDefinition::getOutputResponse)
            .map(OutputResponse::getOutputSchema)
            .orElseThrow(() -> new AssertionError("the trigger must declare a static output schema"));

        for (String segment : path.split("\\.")) {
            if (!(currentProperty instanceof BaseObjectProperty<?> objectProperty)) {
                return Optional.empty();
            }

            Optional<BaseProperty> nextProperty = objectProperty.getProperties()
                .stream()
                .filter(property -> segment.equals(property.getName()))
                .map(BaseProperty.class::cast)
                .findFirst();

            if (nextProperty.isEmpty()) {
                return Optional.empty();
            }

            currentProperty = nextProperty.get();
        }

        return Optional.of(currentProperty);
    }
}
