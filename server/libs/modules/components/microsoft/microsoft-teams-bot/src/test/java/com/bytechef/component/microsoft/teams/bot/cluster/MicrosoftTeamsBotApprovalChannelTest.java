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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.AgentReplyDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.microsoft.teams.bot.MicrosoftTeamsBotComponentHandler;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotApprovalChannelTest {

    private static final String CHANNEL_LINK =
        "https://teams.microsoft.com/l/channel/19%3Aabc%40thread.tacv2/General?groupId=group-1&tenantId=tenant-1";
    private static final String CHANNEL_URL =
        "https://smba.trafficmanager.net/teams/v3/conversations/19%3Aabc%40thread.tacv2/activities";
    private static final String CHAT_URL = "https://smba.trafficmanager.net/teams/v3/conversations/a%3Achat/activities";
    private static final String CONVERSATIONS_URL = "https://smba.trafficmanager.net/teams/v3/conversations";
    private static final String FORM_URL = "https://bytechef.example/resume/signed-id";
    private static final String HINT =
        "You can also type your answer. In a channel or a group chat, mention me.";
    private static final String USER_ID = "00000000-0000-0000-0000-00000000000a";

    private final ApprovalChannelFunction approvalChannelFunction =
        MicrosoftTeamsBotApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();
    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final MockedStatic<BotFrameworkTokens> botFrameworkTokensMockedStatic = mockStatic(
        BotFrameworkTokens.class);
    private final Parameters connectionParameters = MockParametersFactory.create(
        Map.of("tenantId", "tenant-1", "clientId", "app-1", "clientSecret", "secret"));
    private final ClusterElementContext context = mock(ClusterElementContext.class);
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);

    @BeforeEach
    void beforeEach() {
        botFrameworkTokensMockedStatic.when(BotFrameworkTokens::getInstance)
            .thenReturn(botFrameworkTokens);

        when(botFrameworkTokens.getToken("tenant-1", "app-1", "secret")).thenReturn("token-1");
        when(botFrameworkTokens.invalidateToken("tenant-1", "app-1", "secret", "token-1")).thenReturn(true);
        when(context.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(executor.execute()).thenReturn(response);
        when(http.post(anyString())).thenReturn(executor);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("id", "a:chat"));
    }

    @AfterEach
    void afterEach() {
        botFrameworkTokensMockedStatic.close();
    }

    @Test
    void testChannelLinkIsParsed() throws Exception {
        Object result = apply(Map.of("destination", "CHANNEL", "channelLink", CHANNEL_LINK));

        assertEquals(Map.of("id", "a:chat"), result);

        verify(http).post(CHANNEL_URL);
        verify(http, times(1)).post(anyString());

        Map<String, Object> activity = getBodies(1).getFirst();

        assertEquals("message", activity.get("type"));
        assertEquals("You have a new approval request.", activity.get("summary"));
        assertEquals(Map.of("tenant", Map.of("id", "tenant-1")), activity.get("channelData"));

        List<?> attachments = (List<?>) activity.get("attachments");
        Map<?, ?> attachment = (Map<?, ?>) attachments.getFirst();

        assertEquals(1, attachments.size());
        assertEquals("application/vnd.microsoft.card.adaptive", attachment.get("contentType"));
        assertEquals(List.of("Approve", "Discard", "Answer on a page"), getActionTitles(activity));
    }

    @Test
    void testChannelIsTheDefaultDestination() throws Exception {
        apply(Map.of("channelLink", " " + CHANNEL_LINK + " "));

        verify(http).post(CHANNEL_URL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://teams.microsoft.com/l/channel/19%3aabc%40thread.tacv2/General",
        "https://teams.microsoft.com/l/channel/19:abc@thread.tacv2/%F0%9F%9A%80%20News?groupId=g&ngc=true",
        "https://teams.cloud.microsoft/l/channel/19%3Aabc%40thread.tacv2/General?groupId=g&tenantId=t",
        "HTTPS://TEAMS.MICROSOFT.COM/l/channel/19%3Aabc%40thread.tacv2"
    })
    void testOtherFormsOfAChannelLink(String channelLink) throws Exception {
        apply(Map.of("destination", "CHANNEL", "channelLink", channelLink));

        verify(http).post(CHANNEL_URL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "19:abc@thread.tacv2", "General", "http://teams.microsoft.com/l/channel/19%3Aabc%40thread.tacv2/General",
        "https://teams.microsoft.com.evil.example/l/channel/19%3Aabc%40thread.tacv2/General",
        "https://teams.microsoft.com@evil.example/l/channel/19%3Aabc%40thread.tacv2/General",
        "https://user@teams.microsoft.com/l/channel/19%3Aabc%40thread.tacv2/General",
        "https://teams.microsoft.com:8443/l/channel/19%3Aabc%40thread.tacv2/General",
        "https://teams.microsoft.com/l/message/19%3Aabc%40thread.tacv2/1481567603816",
        "https://teams.microsoft.com/l/team/19%3Aabc%40thread.tacv2/conversations?groupId=g",
        "https://teams.microsoft.com/l/channel/19%3Aabc%40thread.v2/General",
        "https://teams.microsoft.com/l/channel/19%3Aabc%40unq.gbl.spaces/General",
        "https://teams.microsoft.com/l/channel/19%3Aa%2F..%2Fb%40thread.tacv2/General",
        "https://teams.microsoft.com/l/channel/19%3Aabc%40thread.tacv2%3Bmessageid%3D1/General",
        "https://teams.microsoft.com/l/channel/%zz/General", "https://teams.microsoft.com/l/channel/", "mailto:a@b.c"
    })
    void testOtherLinksAreRefusedBeforeAnyCall(String channelLink) {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> apply(Map.of("destination", "CHANNEL", "channelLink", channelLink)));

        assertEquals(
            "This is not a link to a Microsoft Teams channel. In Teams, open the menu of the channel and copy its " +
                "link.",
            exception.getMessage());

        verifyNothingIsSent();
    }

    @Test
    void testMissingDestinationIsRefusedBeforeAnyCall() {
        IllegalArgumentException channelException = assertThrows(
            IllegalArgumentException.class, () -> apply(Map.of("conversationId", " ")));
        IllegalArgumentException personException = assertThrows(
            IllegalArgumentException.class, () -> apply(Map.of("destination", "PERSON")));

        assertEquals("Enter the link of the Microsoft Teams channel.", channelException.getMessage());
        assertEquals("Enter the person's Entra object ID.", personException.getMessage());

        verifyNothingIsSent();
    }

    @Test
    void testUnknownDestinationIsRefused() {
        assertThrows(
            IllegalArgumentException.class,
            () -> apply(Map.of("destination", "CHAT", "channelLink", CHANNEL_LINK, "userId", USER_ID)));

        verifyNothingIsSent();
    }

    @Test
    void testEmailIsRefusedAsAPerson() {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> apply(Map.of("destination", "PERSON", "userId", "ana@example.com")));

        assertEquals(
            "Enter the person's Entra object ID; an email address does not work here.", exception.getMessage());

        IllegalArgumentException nameException = assertThrows(
            IllegalArgumentException.class, () -> apply(Map.of("destination", "PERSON", "userId", "Ana")));

        assertEquals("This is not an Entra object ID.", nameException.getMessage());

        verifyNothingIsSent();
    }

    @Test
    void testPersonGetsTheCardInAChat() throws Exception {
        apply(Map.of("destination", "PERSON", "userId", " " + USER_ID + " "));

        verify(http).post(CONVERSATIONS_URL);
        verify(http).post(CHAT_URL);

        List<Map<String, Object>> bodies = getBodies(2);

        assertEquals(
            Map.of(
                "bot", Map.of("id", "app-1"), "members", List.of(Map.of("id", USER_ID)), "isGroup", false, "tenantId",
                "tenant-1", "channelData", Map.of("tenant", Map.of("id", "tenant-1"))),
            bodies.getFirst());
        assertEquals(List.of("Approve", "Discard", "Answer on a page"), getActionTitles(bodies.get(1)));
    }

    @Test
    void testAppThatIsNotInstalledForThePersonIsSaid() {
        ProviderException providerException = new ProviderException(403, "403: ForbiddenOperationException");

        when(executor.execute()).thenThrow(providerException);

        assertInstallTheApp(providerException);
    }

    @Test
    void testChatThatRefusesTheCardIsReported() {
        ProviderException providerException = new ProviderException(403, "403: MessageWritesBlocked");

        when(executor.execute()).thenReturn(response)
            .thenThrow(providerException);

        assertInstallTheApp(providerException);

        verify(http).post(CHAT_URL);
    }

    @Test
    void testFailureAfterTheChatIsCreatedIsReported() {
        ProviderException providerException = new ProviderException(502, "502: Bad Gateway");

        when(executor.execute()).thenReturn(response)
            .thenThrow(providerException);

        assertSame(
            providerException,
            assertThrows(
                ProviderException.class, () -> apply(Map.of("destination", "PERSON", "userId", USER_ID))));
    }

    @Test
    void testAnswerWithoutAChatIsReported() {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> apply(Map.of("destination", "PERSON", "userId", USER_ID)));

        assertEquals("Microsoft Teams did not open a chat with this person.", exception.getMessage());

        verify(http, times(1)).post(anyString());
    }

    @Test
    void testRefusalInAChannelIsNotAboutAPerson() {
        ProviderException providerException = new ProviderException(403, "403: BotNotInConversationRoster");

        when(executor.execute()).thenThrow(providerException);

        assertSame(
            providerException,
            assertThrows(ProviderException.class, () -> apply(Map.of("channelLink", CHANNEL_LINK))));
    }

    @Test
    void testRefusedTokenIsReplacedOnce() throws Exception {
        when(executor.execute()).thenThrow(new ProviderException(401, "Unauthorized"))
            .thenReturn(response);

        apply(Map.of("channelLink", CHANNEL_LINK));

        verify(botFrameworkTokens).invalidateToken("tenant-1", "app-1", "secret", "token-1");
        verify(executor, times(2)).execute();
    }

    @Test
    void testConversationOfTheMessageWins() throws Exception {
        apply(
            Map.of(
                "conversationId", "19:thread@thread.tacv2;messageid=1481567603816", "destination", "PERSON", "userId",
                USER_ID, "channelLink", CHANNEL_LINK));

        verify(http).post(
            "https://smba.trafficmanager.net/teams/v3/conversations/" +
                "19%3Athread%40thread.tacv2%3Bmessageid%3D1481567603816/activities");
        verify(http, times(1)).post(anyString());
    }

    @Test
    void testAddressOfTheMessageIsUsedWithItsConversation() throws Exception {
        apply(Map.of("conversationId", "19:a@thread.tacv2", "serviceUrl", "https://smba.trafficmanager.net/emea/t1/"));

        verify(http).post(
            "https://smba.trafficmanager.net/emea/t1/v3/conversations/19%3Aa%40thread.tacv2/activities");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://evil.example/", "https://smba.trafficmanager.net.evil.example/teams/",
        "http://smba.trafficmanager.net/teams/"
    })
    void testForeignAddressIsRefusedBeforeAnyCall(String serviceUrl) {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> apply(Map.of("conversationId", "19:a@thread.tacv2", "serviceUrl", serviceUrl)));

        assertEquals("This address is not a Microsoft Teams service address.", exception.getMessage());

        verifyNothingIsSent();
        verify(botFrameworkTokens, never()).getToken(any(), any(), any());
    }

    @Test
    void testBlankAddressFallsBackToTheGlobalOne() throws Exception {
        apply(Map.of("conversationId", "19:a@thread.tacv2", "serviceUrl", " "));

        verify(http).post("https://smba.trafficmanager.net/teams/v3/conversations/19%3Aa%40thread.tacv2/activities");
    }

    @Test
    void testAgentChannelSendsItsApprovalsToTheConversation() {
        MicrosoftTeamsBotComponentHandler componentHandler = new MicrosoftTeamsBotComponentHandler();

        ComponentDefinition componentDefinition = componentHandler.getDefinition();

        List<AgentChannelDefinition> agentChannels = componentDefinition.getAgentChannels();

        AgentChannelDefinition agentChannel = agentChannels.getFirst();

        AgentReplyDefinition agentReplyDefinition = agentChannel.getReplyAction()
            .flatMap(ActionDefinition::getAgentReplyDefinition)
            .orElseThrow();

        assertEquals("microsoftTeamsBot", MicrosoftTeamsBotApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getName());
        assertEquals(Optional.of("microsoftTeamsBot"), agentChannel.getApprovalChannelName());
        assertEquals(Optional.of("conversationId"), agentReplyDefinition.getConversationIdProperty());
        assertEquals(Optional.of("serviceUrl"), agentReplyDefinition.getThreadIdProperty());
        assertEquals(
            List.of("conversationId", "serviceUrl", "questionPersonId"),
            MicrosoftTeamsBotApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getProperties()
                .stream()
                .filter(Property::getHidden)
                .map(Property::getName)
                .toList());
    }

    @Test
    void testProactiveSendUsesOnlyTheAllowedAddress() throws Exception {
        apply(
            Map.of(
                "channelLink", CHANNEL_LINK, "serviceUrl", "https://evil.example/", "threadId",
                "https://evil.example/"));
        apply(Map.of("destination", "PERSON", "userId", USER_ID, "serviceUrl", "https://evil.example/"));
        apply(Map.of("conversationId", "../../../evil.example"));

        ArgumentCaptor<String> urlArgumentCaptor = ArgumentCaptor.forClass(String.class);

        verify(http, times(4)).post(urlArgumentCaptor.capture());

        assertEquals(
            List.of(
                CHANNEL_URL, CONVERSATIONS_URL, CHAT_URL,
                "https://smba.trafficmanager.net/teams/v3/conversations/..%2F..%2F..%2Fevil.example/activities"),
            urlArgumentCaptor.getAllValues());
    }

    @Test
    void testQuestionIsSentAsAQuestionCard() throws Exception {
        apply(Map.of("channelLink", CHANNEL_LINK, "requestKind", "QUESTION", "inputs", createQuestion()));

        Map<String, Object> activity = getBodies(1).getFirst();

        assertEquals(List.of("Send", "Answer on a page"), getActionTitles(activity));
        assertEquals("You have a new question.", activity.get("summary"));
    }

    @Test
    void testFormIsSentAsAFormCard() throws Exception {
        apply(
            Map.of(
                "channelLink", CHANNEL_LINK, "requestKind", "FORM", "inputs",
                List.of(Map.of("fieldName", "note", "fieldLabel", "Note", "fieldType", 6))));

        Map<String, Object> activity = getBodies(1).getFirst();

        assertEquals(List.of("Send", "Open the form"), getActionTitles(activity));
        assertEquals("You have a new form.", activity.get("summary"));
    }

    @Test
    void testApprovalWithInputsIsALink() throws Exception {
        apply(Map.of("channelLink", CHANNEL_LINK, "inputs", createQuestion()));

        assertEquals(List.of("Open Approval Form"), getActionTitles(getBodies(1).getFirst()));
    }

    @Test
    void testRestrictedCardCarriesThePageLink() throws Exception {
        apply(
            Map.of(
                "channelLink", CHANNEL_LINK, "respondentsRestricted", true, "respondentPlaces",
                List.of("MICROSOFT_TEAMS_BOT")));

        assertEquals(
            List.of("Approve", "Discard", "Answer on a page"), getActionTitles(getBodies(1).getFirst()));
    }

    @Test
    void testRestrictedRequestWithoutATeamsPersonIsALink() throws Exception {
        apply(
            Map.of("channelLink", CHANNEL_LINK, "respondentsRestricted", true, "respondentPlaces", List.of("SLACK")));
        apply(
            Map.of(
                "channelLink", CHANNEL_LINK, "respondentsRestricted", true, "respondentPlaces", List.of("SLACK"),
                "requestKind", "QUESTION", "inputs", createQuestion()));
        apply(Map.of("channelLink", CHANNEL_LINK, "respondentsRestricted", true));

        List<Map<String, Object>> bodies = getBodies(3);

        assertEquals(List.of("Open Approval Form"), getActionTitles(bodies.getFirst()));
        assertEquals(List.of("Answer"), getActionTitles(bodies.get(1)));
        assertEquals(List.of("Open Approval Form"), getActionTitles(bodies.get(2)));
    }

    @Test
    void testLinkThatNobodyOnTheListCanUseIsRefused() {
        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> apply(
                Map.of(
                    "channelLink", CHANNEL_LINK, "respondentsRestricted", true, "respondentPlaces",
                    List.of("MICROSOFT_TEAMS_BOT"), "inputs", createQuestion())));

        assertEquals(
            "The people on the Who Can Answer list cannot answer this request in a Microsoft Teams message. Add a " +
                "ByteChef account, which can answer on the page.",
            exception.getMessage());

        verifyNothingIsSent();
    }

    @Test
    void testLinkThatAByteChefAccountCanUseIsSent() throws Exception {
        apply(
            Map.of(
                "channelLink", CHANNEL_LINK, "respondentsRestricted", true, "respondentPlaces",
                List.of("MICROSOFT_TEAMS_BOT", "BYTECHEF"), "inputs", createQuestion()));

        assertEquals(List.of("Open Approval Form"), getActionTitles(getBodies(1).getFirst()));
    }

    @Test
    void testQuestionForAPersonHasAHintAndReturnsAReceipt() throws Exception {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("id", "card-1"));

        Object result = apply(createPersonQuestion(Map.of("inputs", createQuestion())));

        assertEquals(new DeliveryReceipt("a:chat", null, "card-1"), result);

        Map<String, Object> activity = getBodies(1).getFirst();

        assertEquals(List.of("Send", "Answer on a page"), getActionTitles(activity));
        assertTrue(getCardTexts(activity).contains(HINT));
    }

    @Test
    void testQuestionThatIsALinkCanStillBeTyped() throws Exception {
        List<Map<String, ?>> inputs = List.of(Map.of("fieldName", "file", "fieldLabel", "File", "fieldType", 99));

        assertInstanceOf(DeliveryReceipt.class, apply(createPersonQuestion(Map.of("inputs", inputs))));

        Map<String, Object> activity = getBodies(1).getFirst();

        assertEquals(List.of("Answer"), getActionTitles(activity));
        assertTrue(getCardTexts(activity).contains(HINT));
    }

    @Test
    void testRestrictedQuestionForAListedTeamsPersonCanBeTyped() throws Exception {
        List<Map<String, ?>> inputs = List.of(Map.of("fieldName", "file", "fieldLabel", "File", "fieldType", 99));

        Object result = apply(
            createPersonQuestion(
                Map.of(
                    "inputs", inputs, "respondentsRestricted", true, "respondentPlaces",
                    List.of("MICROSOFT_TEAMS_BOT"))));

        assertInstanceOf(DeliveryReceipt.class, result);
    }

    @Test
    void testOnlyAQuestionForAPersonWhoMayAnswerInTeamsCanBeTyped() throws Exception {
        List<Object> results = List.of(
            apply(Map.of("conversationId", "a:chat", "requestKind", "QUESTION", "inputs", createQuestion())),
            apply(createPersonQuestion(Map.of("inputs", createQuestion(), "questionPersonId", " "))),
            apply(createPersonQuestion(Map.of("inputs", createQuestion(), "requestKind", "FORM"))),
            apply(Map.of("conversationId", "a:chat", "questionPersonId", "29:ana")),
            apply(
                createPersonQuestion(
                    Map.of(
                        "inputs", createQuestion(), "respondentsRestricted", true, "respondentPlaces",
                        List.of("SLACK")))));

        for (Object result : results) {
            assertEquals(Map.of("id", "a:chat"), result);
        }

        for (Map<String, Object> activity : getBodies(5)) {
            assertFalse(getCardTexts(activity).contains(HINT));
        }
    }

    @Test
    void testQuestionThatTeamsAcceptsWithoutAnIdHasNoReceipt() throws Exception {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());

        assertEquals(Map.of(), apply(createPersonQuestion(Map.of("inputs", createQuestion()))));
    }

    @Test
    void testSummaryHoldsNoTextOfTheRequest() throws Exception {
        apply(Map.of("channelLink", CHANNEL_LINK, "formTitle", "<at>everyone</at>"));

        assertFalse(
            String.valueOf(getBodies(1).getFirst()
                .get("summary"))
                .contains("everyone"));
    }

    private Object apply(Map<String, ?> inputParameters) throws Exception {
        Map<String, Object> parameters = new HashMap<>(
            Map.of("formTitle", "Pay", "formDescription", "Pay the invoice?", "resumeId", "signed-id"));

        parameters.putAll(inputParameters);

        return approvalChannelFunction.apply(
            MockParametersFactory.create(parameters), connectionParameters, FORM_URL, context);
    }

    private void assertInstallTheApp(ProviderException cause) {
        ProviderException exception = assertThrows(
            ProviderException.class, () -> apply(Map.of("destination", "PERSON", "userId", USER_ID)));

        assertEquals(
            "The bot cannot write to this person. The app is not installed for them in Teams yet, or they blocked it.",
            exception.getMessage());
        assertEquals(403, exception.getStatusCode());
        assertSame(cause, exception.getCause());
    }

    private static Map<String, Object> createPersonQuestion(Map<String, ?> inputParameters) {
        Map<String, Object> parameters = new HashMap<>(
            Map.of("conversationId", "a:chat", "questionPersonId", "29:ana", "requestKind", "QUESTION"));

        parameters.putAll(inputParameters);

        return parameters;
    }

    private static List<Map<String, ?>> createQuestion() {
        return List.of(
            Map.of(
                "fieldName", "question_0", "fieldLabel", "Size?", "fieldType", 11, "fieldOptions",
                List.of(Map.of("label", "Small", "value", "option_0"))),
            Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6));
    }

    private static List<Object> getActionTitles(Map<String, Object> activity) {
        List<?> attachments = (List<?>) activity.get("attachments");
        Map<?, ?> attachment = (Map<?, ?>) attachments.getFirst();
        Map<?, ?> card = (Map<?, ?>) attachment.get("content");
        List<Object> actions = new ArrayList<>();

        for (Object element : (List<?>) card.get("body")) {
            if (((Map<?, ?>) element).get("actions") instanceof List<?> bodyActions) {
                actions.addAll(bodyActions);
            }
        }

        actions.addAll((List<?>) card.get("actions"));

        return actions.stream()
            .map(action -> (Object) ((Map<?, ?>) action).get("title"))
            .toList();
    }

    private static List<Object> getCardTexts(Map<String, Object> activity) {
        List<?> attachments = (List<?>) activity.get("attachments");
        Map<?, ?> attachment = (Map<?, ?>) attachments.getFirst();
        Map<?, ?> card = (Map<?, ?>) attachment.get("content");
        List<Object> texts = new ArrayList<>();

        for (Object element : (List<?>) card.get("body")) {
            texts.add(((Map<?, ?>) element).get("text"));
        }

        return texts;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getBodies(int count) {
        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor, times(count)).body(bodyArgumentCaptor.capture());

        return bodyArgumentCaptor.getAllValues()
            .stream()
            .map(body -> (Map<String, Object>) body.getContent())
            .toList();
    }

    private void verifyNothingIsSent() {
        verify(context, never()).http(any());
    }
}
