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

package com.bytechef.component.infobip.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.AgentReplyDefinition;
import com.bytechef.component.definition.AgentRequestDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.infobip.InfobipComponentHandler;
import com.bytechef.component.infobip.action.InfobipSendWhatsappTextMessageAction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class InfobipNewWhatsAppMessageTriggerAgentChannelTest {

    private static final TriggerDefinition TRIGGER_DEFINITION = InfobipNewWhatsAppMessageTrigger.TRIGGER_DEFINITION;

    private static final ActionDefinition REPLY_ACTION_DEFINITION =
        InfobipSendWhatsappTextMessageAction.ACTION_DEFINITION;

    @Test
    void testRequestPathsAddressTheSimplifiedOutput() {
        AgentRequestDefinition agentRequestDefinition = getAgentRequestDefinition();

        assertEquals("conversationId", agentRequestDefinition.getConversationIdPath());
        assertEquals("message", agentRequestDefinition.getMessagePath());
        assertEquals(Optional.of("attachments"), agentRequestDefinition.getAttachmentsPath());
    }

    @Test
    void testDeclaredPathsResolveAgainstARealInboundWhatsAppPayload() {
        Map<String, Object> payload = Map.of(
            "results", List.of(
                Map.of(
                    "from", "385915555555", "to", "447860099299", "integrationType", "WHATSAPP",
                    "receivedAt", "2026-12-12T10:00:00.000+0000", "messageId", "ABGGFlA5FpafAgo6EhmKtODDfg",
                    "message", Map.of("text", "Hi, where is my order?", "type", "TEXT"),
                    "contact", Map.of("name", "Ana"),
                    "price", Map.of("pricePerMessage", 0, "currency", "EUR"))),
            "messageCount", 1, "pendingMessageCount", 0);

        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(payload);

        Object result = InfobipNewWhatsAppMessageTrigger.dynamicWebhookRequest(
            MockParametersFactory.create(getAgentChannelDefinition().getTriggerParameters()), null, null, null,
            webhookBody, null, null, null);

        List<?> requests = assertInstanceOf(List.class, result);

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
    void testTriggerAlreadyRequiresTheChannelRowNumber() {
        Property numberProperty = getTriggerProperty("number");

        assertTrue(
            numberProperty.getRequired(),
            "number is required on the trigger already, so the reply's sender can never be unset on a channel row");
        assertEquals(Property.Type.STRING, numberProperty.getType());
    }

    @Test
    void testReplyAddressesTheInboundSenderAndCarriesTheAgentText() {
        AgentReplyDefinition agentReplyDefinition = getAgentReplyDefinition();

        assertEquals(
            Optional.of("to"), agentReplyDefinition.getConversationIdProperty(),
            "the reply is addressed to the recipient number, which the envelope fills from the inbound sender");
        assertEquals("text", agentReplyDefinition.getMessageProperty());
        assertTrue(
            agentReplyDefinition.getAttachmentsProperty()
                .isEmpty(),
            "sendWhatsappTextMessage declares no attachments property, matching the unbound request half");
    }

    @Test
    void testReplySenderComesFromTheChannelRowNumber() {
        AgentReplyDefinition agentReplyDefinition = getAgentReplyDefinition();

        assertEquals(
            Map.of(
                "number", "from", "fallbackTemplateName", "fallbackTemplateName", "fallbackTemplateLanguage",
                "fallbackTemplateLanguage"),
            agentReplyDefinition.getChannelParameters(),
            "the channel row's number fills the action's from and its reply template fills the fallback template");
        assertEquals(
            Map.of(), agentReplyDefinition.getFixedParameters(),
            "sendWhatsappTextMessage needs no property pinned to a constant: from, to and text are all reachable");
    }

    @Test
    void testChannelPairsTheTriggerAndTheReplyActionUnderTheStoredKey() {
        AgentChannelDefinition agentChannelDefinition = getAgentChannelDefinition();

        assertEquals("infobip", agentChannelDefinition.getName(), "the stored channel key must not drift");
        assertEquals(Optional.of("Infobip (WhatsApp)"), agentChannelDefinition.getTitle());
        assertEquals(
            Optional.of("whatsApp"), agentChannelDefinition.getApprovalChannelName(),
            "approvals reach the user through the component's own whatsApp approval channel element, whose name is "
                + "not the channel key");

        TriggerDefinition triggerDefinition = agentChannelDefinition.getTrigger();

        assertEquals(TRIGGER_DEFINITION.getName(), triggerDefinition.getName());

        ActionDefinition actionDefinition = agentChannelDefinition.getReplyAction()
            .orElseThrow();

        assertEquals(REPLY_ACTION_DEFINITION.getName(), actionDefinition.getName());

        assertEquals(
            Map.of("simplifiedOutput", true), agentChannelDefinition.getTriggerParameters(),
            "the channel pins simplifiedOutput so the request paths address flat fields instead of crossing Infobip's "
                + "results array");
    }

    @Test
    void testOnlyTheWhatsAppChannelIsDeclared() {
        AgentChannelDefinition agentChannelDefinition = getAgentChannelDefinition();

        assertEquals(
            "newWhatsappMessage", agentChannelDefinition.getTrigger()
                .getName(),
            "the sole declared channel is the WhatsApp one; newSMS is deliberately left undeclared");
    }

    private static AgentChannelDefinition getAgentChannelDefinition() {
        InfobipComponentHandler infobipComponentHandler = new InfobipComponentHandler();

        ComponentDefinition componentDefinition = infobipComponentHandler.getDefinition();

        List<AgentChannelDefinition> agentChannelDefinitions = componentDefinition.getAgentChannels();

        assertEquals(1, agentChannelDefinitions.size(), "the infobip component declares exactly one agent channel");

        return agentChannelDefinitions.getFirst();
    }

    private static AgentReplyDefinition getAgentReplyDefinition() {
        return REPLY_ACTION_DEFINITION.getAgentReplyDefinition()
            .orElseThrow(() -> new AssertionError("the reply action must declare an agentReply descriptor"));
    }

    private static AgentRequestDefinition getAgentRequestDefinition() {
        return TRIGGER_DEFINITION.getAgentRequestDefinition()
            .orElseThrow(() -> new AssertionError("the trigger must declare an agentRequest descriptor"));
    }

    private static Property getTriggerProperty(String name) {
        List<? extends Property> properties = TRIGGER_DEFINITION.getProperties();

        return properties.stream()
            .filter(property -> name.equals(property.getName()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("property '%s' must be declared".formatted(name)));
    }
}
