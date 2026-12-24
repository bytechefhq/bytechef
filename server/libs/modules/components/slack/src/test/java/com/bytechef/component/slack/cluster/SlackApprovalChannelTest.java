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

package com.bytechef.component.slack.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.StringProperty;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
@SuppressWarnings("unchecked")
class SlackApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final Map<String, Object> SIGNED_CONNECTION = Map.of("signingSecret", "secret");
    private static final Map<String, Object> SLACK_RESPONSE = Map.of("ok", true, "channel", "C9", "ts", "1710.0002");
    private static final String THREAD_ID = "1710.0001";
    private static final List<Map<String, Object>> QUESTION_INPUTS = List.of(
        Map.of(
            "fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 11, "required", false,
            "fieldOptions", List.of(Map.of("label", "Red", "value", "option_0"))),
        Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6, "required", false));

    @Test
    void testRespondentSearchIsHiddenOptionalAndListsUsers() throws Exception {
        Property respondentSearch = SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getProperties()
            .stream()
            .filter(property -> "respondentSearch".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        assertThat(respondentSearch.getHidden()).isTrue();
        assertThat(respondentSearch.getRequired()).isFalse();
        assertThat(respondentSearch).isInstanceOf(StringProperty.class);

        OptionsDataSource<?> optionsDataSource = ((StringProperty) respondentSearch).getOptionsDataSource()
            .orElseThrow();
        ActionContext context = mock(ActionContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.queryParameters(any(Object[].class))).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of(
                "ok", true, "members",
                List.of(
                    Map.of("name", "ana", "id", "U1", "real_name", "Ana Horvat"),
                    Map.of("name", "robot", "id", "U2", "is_bot", true))));

        OptionsFunction<String> optionsFunction = (OptionsFunction<String>) optionsDataSource.getOptions();

        List<? extends Option<String>> options = optionsFunction.apply(
            MockParametersFactory.create(Map.of("channel", "C1")), MockParametersFactory.create(Map.of()), Map.of(),
            "an", context);

        assertThat(options).extracting(Option::getLabel, Option::getValue)
            .containsExactly(tuple("Ana Horvat (@ana)", "U1"));
    }

    @Test
    void testRespondentSearchIsNotSentToSlack() throws Exception {
        Map<String, Object> inputParameters = Map.of("channel", "C1", "inputs", List.of());
        Map<String, Object> inputParametersWithSearch = new HashMap<>(inputParameters);

        inputParametersWithSearch.put("respondentSearch", "U1");

        Map<String, Object> connection = Map.of("signingSecret", "secret");

        assertThat(send(inputParametersWithSearch, connection)).isEqualTo(send(inputParameters, connection));
    }

    @Test
    void testEscapeMrkdwnNeutralizesLinkSyntax() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("<https://evil.example|Approve here>"))
            .isEqualTo("&lt;https://evil.example|Approve here&gt;")
            .doesNotContain("<")
            .doesNotContain(">");
    }

    @Test
    void testEscapeMrkdwnEscapesAmpersandBeforeAngleBrackets() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("a & b < c > d")).isEqualTo("a &amp; b &lt; c &gt; d");
    }

    @Test
    void testEscapeMrkdwnLeavesBenignTextUnchanged() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("Approve the expense report"))
            .isEqualTo("Approve the expense report");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testLongDescriptionIsShortenedToFitASection() throws Exception {
        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("ok", true));

        ApprovalChannelFunction approvalChannelFunction = SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "channel", "C1", "inputs", List.of(), ApprovalChannelFunction.FORM_DESCRIPTION,
                    "word & ".repeat(1000))),
            MockParametersFactory.create(Map.of("signingSecret", "secret")), "https://example.com/approval/abc",
            context);

        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();
        List<Map<String, Object>> blocks = (List<Map<String, Object>>) content.get("blocks");
        Map<String, ?> section = blocks.getFirst();
        Map<String, String> text = (Map<String, String>) section.get("text");

        assertThat(text.get("text")).hasSizeLessThanOrEqualTo(3000)
            .contains(
                "This request is shortened. Read all of it before you decide: https://example.com/approval/abc");
    }

    @Test
    void testQuestionWithASigningSecretShowsTheChoices() throws Exception {
        List<Map<String, Object>> blocks = send(
            questionParameters("Which one?", QUESTION_INPUTS), Map.of("signingSecret", "secret"));

        assertThat(blocks).hasSize(5);
        assertThat(blocks.get(1)).containsEntry("block_id", "answer:question_0");
        assertThat(blocks.get(2)).containsEntry("block_id", "answer:question_0_other");

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(3)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()).containsEntry("action_id", "question_submit")
            .containsEntry("value", "abc");
    }

    @Test
    void testQuestionWithoutASigningSecretShowsAnAnswerLink() throws Exception {
        List<Map<String, Object>> blocks = send(questionParameters("Which one?", QUESTION_INPUTS), Map.of());

        assertThat(blocks).hasSize(2);

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()).containsEntry("url", FORM_URL)
            .doesNotContainKey("action_id");
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Answer"));
    }

    @Test
    void testQuestionWithoutUsableInputsShowsAnAnswerLink() throws Exception {
        List<Map<String, Object>> unusableInputs = List.of(
            Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 11, "fieldOptions", List.of()),
            Map.of("fieldName", "question_1", "fieldLabel", "Which day?", "fieldType", 99));

        for (List<Map<String, Object>> inputs : List.of(List.<Map<String, Object>>of(), unusableInputs)) {
            for (Map<String, Object> connection : List.of(
                Map.<String, Object>of(), Map.<String, Object>of("signingSecret", "secret"))) {

                List<Map<String, Object>> blocks = send(questionParameters("Which one?", inputs), connection);

                assertThat(blocks).hasSize(2);
                assertThat(blocks.get(1)
                    .get("elements")).isEqualTo(
                        List.of(
                            Map.of(
                                "type", "button", "text", Map.of("type", "plain_text", "text", "Answer"), "style",
                                "primary", "url", FORM_URL)));
            }
        }
    }

    @Test
    void testApprovalWithoutInputsKeepsItsButtons() throws Exception {
        Map<String, Object> parameters = Map.of("channel", "C1", "inputs", List.of());

        assertThat(getButtonTexts(send(parameters, Map.of("signingSecret", "secret")))).containsExactly(
            Map.of("type", "plain_text", "text", "Approve"), Map.of("type", "plain_text", "text", "Discard"));
        assertThat(getButtonTexts(send(parameters, Map.of()))).containsExactly(
            Map.of("type", "plain_text", "text", "Approve"), Map.of("type", "plain_text", "text", "Discard"));
    }

    @Test
    void testQuestionTextCannotMentionTheChannel() throws Exception {
        List<Map<String, Object>> blocks = send(questionParameters("<!channel> Which one?", QUESTION_INPUTS),
            Map.of("signingSecret", "secret"));

        Map<String, String> text = (Map<String, String>) blocks.getFirst()
            .get("text");

        assertThat(text.get("text")).contains("&lt;!channel&gt;")
            .doesNotContain("<!channel>");
    }

    @Test
    void testLongQuestionsFitTheSection() throws Exception {
        List<Map<String, Object>> blocks = send(
            questionParameters("&".repeat(20_000), QUESTION_INPUTS), Map.of("signingSecret", "secret"));

        Map<String, String> text = (Map<String, String>) blocks.getFirst()
            .get("text");

        assertThat(text.get("text")).hasSizeLessThanOrEqualTo(3000)
            .doesNotContainPattern("&(?!(amp|lt|gt);)");
    }

    @Test
    void testApprovalWithInputsIsUnchanged() throws Exception {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("channel", "C1");
        parameters.put("inputs", QUESTION_INPUTS);
        parameters.put(ApprovalChannelFunction.FORM_TITLE, "Approve?");

        List<Map<String, Object>> blocks = send(parameters, Map.of("signingSecret", "secret"));

        assertThat(blocks).hasSize(2);

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Open Approval Form"));
    }

    @Test
    void testRestrictedWithoutTheSecretRefusesToDeliver() {
        for (Map<String, Object> parameters : List.of(
            restricted(Map.of("channel", "C1", "inputs", List.of())),
            restricted(questionParameters("Which one?", QUESTION_INPUTS)))) {

            for (Map<String, Object> connection : List.of(
                Map.<String, Object>of(), Map.<String, Object>of("signingSecret", " "))) {

                ClusterElementContext context = mock(ClusterElementContext.class);

                ApprovalChannelFunction approvalChannelFunction =
                    SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

                assertThatThrownBy(
                    () -> approvalChannelFunction.apply(
                        MockParametersFactory.create(parameters), MockParametersFactory.create(connection), FORM_URL,
                        context))
                            .hasMessage(
                                "Who Can Answer needs the Signing Secret on this connection, so the people on the " +
                                    "list can be recognized.");

                verifyNoInteractions(context);
            }
        }
    }

    @Test
    void testRestrictedMessageCarriesThePageLink() throws Exception {
        Map<String, Object> pageLinkBlock = Map.of(
            "type", "context", "elements",
            List.of(Map.of("type", "mrkdwn", "text", "<" + FORM_URL + "|Answer on a page instead>")));

        Map<String, Object> parameters = Map.of("channel", "C1", "inputs", List.of());

        List<Map<String, Object>> approvalBlocks = send(restricted(parameters), Map.of("signingSecret", "secret"));

        assertThat(getButtonTexts(approvalBlocks)).containsExactly(
            Map.of("type", "plain_text", "text", "Approve"), Map.of("type", "plain_text", "text", "Discard"));
        assertThat(approvalBlocks).hasSize(3);
        assertThat(approvalBlocks.getLast()).isEqualTo(pageLinkBlock);

        List<Map<String, Object>> questionBlocks = send(
            restricted(questionParameters("Which one?", QUESTION_INPUTS)), Map.of("signingSecret", "secret"));

        assertThat(questionBlocks.getLast()).isEqualTo(pageLinkBlock);

        assertThat(send(parameters, Map.of("signingSecret", "secret"))).hasSize(2);
    }

    @Test
    void testRestrictedMessageThatCanOnlyCarryALinkNeedsAByteChefAccount() throws Exception {
        Map<String, Object> approvalWithInputs = Map.of("channel", "C1", "inputs", QUESTION_INPUTS);
        Map<String, Object> formWithADate = formParameters("FORM");

        formWithADate.put("inputs", List.of(Map.of("fieldName", "day", "fieldLabel", "Day", "fieldType", 2)));

        Map<String, Object> questionWithoutInputs = questionParameters("Which one?", List.of());
        Map<String, Object> connection = Map.of("signingSecret", "secret");

        for (Map<String, Object> parameters : List.of(approvalWithInputs, formWithADate, questionWithoutInputs)) {
            assertThatThrownBy(() -> send(restricted(parameters, "SLACK", "TELEGRAM"), connection))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(
                    "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a " +
                        "ByteChef account, which can answer on the page.");

            assertOnlyTheFormLink(
                send(restricted(parameters, "SLACK", "BYTECHEF"), connection),
                parameters == approvalWithInputs ? "Open Approval Form" : "Answer");
        }
    }

    @Test
    void testRestrictedMessageForOtherPlacesHasOnlyThePageLinkAndNeedsNoSecret() throws Exception {
        for (Map<String, Object> connection : List.of(
            Map.<String, Object>of(), Map.<String, Object>of("signingSecret", "secret"))) {

            for (String place : List.of("TELEGRAM", "BYTECHEF")) {
                assertOnlyTheFormLink(
                    send(restricted(Map.of("channel", "C1", "inputs", List.of()), place), connection),
                    "Open Approval Form");
                assertOnlyTheFormLink(
                    send(restricted(questionParameters("Which one?", QUESTION_INPUTS), place), connection), "Answer");
            }
        }
    }

    @Test
    void testQuestionPlacePropertiesAreHiddenAndOptional() {
        for (String propertyName : List.of("questionThreadId", "questionPersonId")) {
            Property property = SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getProperties()
                .stream()
                .filter(curProperty -> propertyName.equals(curProperty.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(property).isInstanceOf(StringProperty.class);
            assertThat(property.getHidden()).isTrue();
            assertThat(property.getRequired()).isFalse();
        }
    }

    @Test
    void testElementDoesNotDeclareTheThreadOfAMessage() {
        assertThat(SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getProperties())
            .extracting(Property::getName)
            .doesNotContain("thread_ts");
    }

    @Test
    void testQuestionGoesToTheThreadItCameFrom() throws Exception {
        for (Map<String, Object> connection : List.of(SIGNED_CONNECTION, Map.<String, Object>of())) {
            Delivery delivery = deliver(conversationQuestion("C1", THREAD_ID, "U1"), connection);

            assertThat(delivery.content()).containsEntry("thread_ts", THREAD_ID)
                .containsEntry("channel", "C1");
        }
    }

    @Test
    void testQuestionWithoutAThreadSendsNoThread() throws Exception {
        for (String threadId : Arrays.asList(null, "", " ")) {
            Delivery delivery = deliver(conversationQuestion("C1", threadId, "U1"), SIGNED_CONNECTION);

            assertThat(delivery.content()
                .get("thread_ts")).isNull();
            assertThat(delivery.result()).isEqualTo(new DeliveryReceipt("C9", null, "1710.0002"));
        }
    }

    @Test
    void testQuestionInAConversationReturnsAReceipt() throws Exception {
        Delivery delivery = deliver(conversationQuestion("C1", THREAD_ID, "U1"), SIGNED_CONNECTION);

        assertThat(delivery.result()).isEqualTo(new DeliveryReceipt("C9", THREAD_ID, "1710.0002"));
    }

    @Test
    void testRestrictedQuestionForSlackCanBeAnsweredByTyping() throws Exception {
        Delivery delivery = deliver(
            restricted(conversationQuestion("C1", THREAD_ID, "U1"), "SLACK", "BYTECHEF"), SIGNED_CONNECTION);

        assertThat(delivery.blocks()).contains(hintBlock("You can also type your answer: reply in this thread."));
        assertThat(delivery.result()).isEqualTo(new DeliveryReceipt("C9", THREAD_ID, "1710.0002"));
    }

    @Test
    void testQuestionInAChannelSaysToReplyInTheThread() throws Exception {
        Delivery delivery = deliver(conversationQuestion("C1", THREAD_ID, "U1"), SIGNED_CONNECTION);

        assertThat(delivery.blocks()).contains(hintBlock("You can also type your answer: reply in this thread."));
    }

    @Test
    void testQuestionInADirectMessageSaysToTypeHere() throws Exception {
        Delivery delivery = deliver(conversationQuestion("D1", null, "U1"), SIGNED_CONNECTION);

        assertThat(delivery.blocks()).contains(hintBlock("You can also type your answer here."));
    }

    @Test
    void testNoHintAndNoReceiptWhenATypedAnswerIsNotExpected() throws Exception {
        for (String personId : Arrays.asList(null, "", " ")) {
            assertNoTypedAnswer(deliver(conversationQuestion("C1", THREAD_ID, personId), SIGNED_CONNECTION));
        }

        Map<String, Object> question = conversationQuestion("C1", THREAD_ID, "U1");

        assertNoTypedAnswer(deliver(question, Map.of()));
        assertNoTypedAnswer(deliver(question, Map.of("signingSecret", " ")));
        assertNoTypedAnswer(deliver(restricted(question, "BYTECHEF"), SIGNED_CONNECTION));

        Map<String, Object> questionWithoutInputs = new HashMap<>(question);

        questionWithoutInputs.put("inputs", List.of());

        assertNoTypedAnswer(deliver(questionWithoutInputs, SIGNED_CONNECTION));
    }

    @Test
    void testNoReceiptWhenSlackDoesNotNameTheMessage() throws Exception {
        for (Map<String, Object> slackResponse : List.of(
            Map.<String, Object>of("ok", true, "channel", "C9"),
            Map.<String, Object>of("ok", true, "ts", "1710.0002"))) {

            LoggedDelivery loggedDelivery = deliverAndCaptureLog(
                conversationQuestion("C1", THREAD_ID, "U1"), slackResponse);

            Delivery delivery = loggedDelivery.delivery();

            assertThat(delivery.result()).isEqualTo(slackResponse);
            assertThat(loggedDelivery.warnings()).singleElement()
                .asString()
                .contains("cannot be answered with a typed reply")
                .doesNotContain("Which one?", "secret", FORM_URL);
        }
    }

    @Test
    void testNoWarningWhenATypedAnswerIsPossibleOrNotExpected() throws Exception {
        LoggedDelivery answerableDelivery = deliverAndCaptureLog(
            conversationQuestion("C1", THREAD_ID, "U1"), SLACK_RESPONSE);
        LoggedDelivery personlessDelivery = deliverAndCaptureLog(
            conversationQuestion("C1", THREAD_ID, null), Map.of("ok", true));

        assertThat(answerableDelivery.warnings()).isEmpty();
        assertThat(personlessDelivery.warnings()).isEmpty();
    }

    @Test
    void testFormAndApprovalIgnoreTheConversation() throws Exception {
        Map<String, Object> approval = Map.of("channel", "C1", "inputs", List.of());

        for (Map<String, Object> parameters : List.of(approval, formParameters(null), formParameters("FORM"))) {
            for (Map<String, Object> connection : List.of(SIGNED_CONNECTION, Map.<String, Object>of())) {
                Map<String, Object> conversationParameters = new HashMap<>(parameters);

                conversationParameters.put("questionThreadId", THREAD_ID);
                conversationParameters.put("questionPersonId", "U1");

                Delivery delivery = deliver(conversationParameters, connection);

                assertThat(delivery).isEqualTo(deliver(parameters, connection));
                assertThat(delivery.content()
                    .get("thread_ts")).isNull();
                assertNoTypedAnswer(delivery);
            }
        }
    }

    private static void assertNoTypedAnswer(Delivery delivery) {
        List<Map<String, Object>> blocks = delivery.blocks();

        assertThat(delivery.result()).isEqualTo(SLACK_RESPONSE);
        assertThat(blocks.toString()).doesNotContain("type your answer");
    }

    private static Map<String, Object> conversationQuestion(String channel, String threadId, String personId) {
        Map<String, Object> parameters = questionParameters("Which one?", QUESTION_INPUTS);

        parameters.put("channel", channel);
        parameters.put("questionThreadId", threadId);
        parameters.put("questionPersonId", personId);

        return parameters;
    }

    private static Map<String, Object> hintBlock(String text) {
        return Map.of("type", "context", "elements", List.of(Map.of("type", "plain_text", "text", text)));
    }

    private static void assertOnlyTheFormLink(List<Map<String, Object>> blocks, String label) {
        assertThat(blocks).hasSize(2);
        assertThat(blocks.get(1)
            .get("elements")).isEqualTo(
                List.of(
                    Map.of(
                        "type", "button", "text", Map.of("type", "plain_text", "text", label), "style", "primary",
                        "url", FORM_URL)));
    }

    private static Map<String, Object> restricted(Map<String, Object> inputParameters) {
        return restricted(inputParameters, "SLACK");
    }

    private static Map<String, Object> restricted(Map<String, Object> inputParameters, String... places) {
        Map<String, Object> parameters = new HashMap<>(inputParameters);

        parameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
        parameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, List.of(places));

        return parameters;
    }

    private static List<Object> getButtonTexts(List<Map<String, Object>> blocks) {
        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        return elements.stream()
            .map(element -> element.get("text"))
            .toList();
    }

    private static Map<String, Object> questionParameters(String description, List<Map<String, Object>> inputs) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("channel", "C1");
        parameters.put("inputs", inputs);
        parameters.put(ApprovalChannelFunction.FORM_DESCRIPTION, description);
        parameters.put(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION);

        return parameters;
    }

    private static List<Map<String, Object>> send(Map<String, Object> inputParameters, Map<String, Object> connection)
        throws Exception {

        Delivery delivery = deliver(inputParameters, connection);

        return delivery.blocks();
    }

    private static Delivery deliver(Map<String, Object> inputParameters, Map<String, Object> connection)
        throws Exception {

        return deliver(inputParameters, connection, SLACK_RESPONSE);
    }

    private static Delivery deliver(
        Map<String, Object> inputParameters, Map<String, Object> connection, Map<String, Object> slackResponse)
        throws Exception {

        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(slackResponse);

        ApprovalChannelFunction approvalChannelFunction = SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        Object result = approvalChannelFunction.apply(
            MockParametersFactory.create(inputParameters), MockParametersFactory.create(connection), FORM_URL,
            context);

        Body body = bodyArgumentCaptor.getValue();

        return new Delivery((Map<String, Object>) body.getContent(), result);
    }

    private static LoggedDelivery deliverAndCaptureLog(
        Map<String, Object> inputParameters, Map<String, Object> slackResponse) throws Exception {

        Logger logger = (Logger) LoggerFactory.getLogger(SlackApprovalChannel.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            Delivery delivery = deliver(inputParameters, SIGNED_CONNECTION, slackResponse);

            return new LoggedDelivery(
                delivery, listAppender.list.stream()
                    .filter(loggingEvent -> Level.WARN.equals(loggingEvent.getLevel()))
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList());
        } finally {
            logger.detachAppender(listAppender);
        }
    }

    @Test
    void testFormLinkSaysAnswer() throws Exception {
        List<Map<String, Object>> blocks = send(formParameters("FORM"), Map.of());

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Answer"));
        assertThat(elements.getFirst()).containsEntry("url", FORM_URL);
    }

    @Test
    void testApprovalWithInputsStillSaysOpenApprovalForm() throws Exception {
        List<Map<String, Object>> blocks = send(formParameters(null), Map.of("signingSecret", "secret"));

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Open Approval Form"));
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalButtons() throws Exception {
        Map<String, Object> parameters = formParameters("FORM");

        parameters.put("inputs", List.of());

        List<Map<String, Object>> blocks = send(parameters, Map.of("signingSecret", "secret"));

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(1)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Answer"));
        assertThat(elements.getFirst()).containsEntry("url", FORM_URL)
            .doesNotContainKey("action_id");
    }

    @Test
    void testFormWithTextAndChoicesShowsTheFields() throws Exception {
        Map<String, Object> parameters = formParameters("FORM");

        parameters.put(
            "inputs",
            List.of(
                Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 5, "required", true),
                Map.of("fieldName", "name", "fieldLabel", "Name", "fieldType", 6),
                Map.of(
                    "fieldName", "size", "fieldLabel", "Size", "fieldType", 11, "fieldOptions",
                    List.of(Map.of("label", "Small", "value", "s"), Map.of("label", "Large", "value", "l"))),
                Map.of(
                    "fieldName", "color", "fieldLabel", "Color", "fieldType", 7, "fieldOptions",
                    List.of(Map.of("label", "Red", "value", "red")))));

        List<Map<String, Object>> blocks = send(parameters, Map.of("signingSecret", "secret"));

        assertThat(blocks).hasSize(7);
        assertThat(blocks.subList(1, 5))
            .extracting(block -> block.get("block_id"))
            .containsExactly("answer:reason", "answer:name", "answer:size", "answer:color");

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(5)
            .get("elements");

        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst()).containsEntry("action_id", "form_submit")
            .containsEntry("value", "abc");
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Send answer"));
    }

    @Test
    void testFormWithADateShowsOneAnswerLink() throws Exception {
        Map<String, Object> parameters = formParameters("FORM");

        parameters.put(
            "inputs",
            List.of(
                Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6),
                Map.of("fieldName", "due", "fieldLabel", "Due", "fieldType", 2)));

        assertOneAnswerLink(send(parameters, Map.of("signingSecret", "secret")));
    }

    @Test
    void testSelectWithElevenOptionsShowsOneAnswerLink() throws Exception {
        List<Map<String, Object>> options = new ArrayList<>();

        for (int index = 0; index < 11; index++) {
            options.add(Map.of("label", "Option " + index, "value", "option_" + index));
        }

        Map<String, Object> parameters = formParameters("FORM");

        parameters.put(
            "inputs",
            List.of(Map.of("fieldName", "pick", "fieldLabel", "Pick", "fieldType", 7, "fieldOptions", options)));

        assertOneAnswerLink(send(parameters, Map.of("signingSecret", "secret")));
    }

    @Test
    void testFormWithADefaultValueShowsOneAnswerLink() throws Exception {
        Map<String, Object> parameters = formParameters("FORM");

        parameters.put(
            "inputs",
            List.of(
                Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "defaultValue", "Monthly")));

        assertOneAnswerLink(send(parameters, Map.of("signingSecret", "secret")));
    }

    @Test
    void testQuestionWithADefaultValueStillShowsTheChoices() throws Exception {
        Map<String, Object> input = new HashMap<>(QUESTION_INPUTS.getFirst());

        input.put("defaultValue", "option_0");

        List<Map<String, Object>> blocks = send(
            questionParameters("Which one?", List.of(input)), Map.of("signingSecret", "secret"));

        assertThat(blocks.get(1)).containsEntry("block_id", "answer:question_0");
    }

    @Test
    void testFormWithoutASigningSecretShowsOneAnswerLink() throws Exception {
        assertOneAnswerLink(send(formParameters("FORM"), Map.of()));
    }

    @Test
    void testFormWithAFieldOfEveryOtherTypeShowsOneAnswerLink() throws Exception {
        for (int fieldType : List.of(1, 2, 3, 8, 9, 10, 12, 13)) {
            Map<String, Object> parameters = formParameters("FORM");

            parameters.put(
                "inputs",
                List.of(
                    Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6),
                    Map.of("fieldName", "other", "fieldLabel", "Other", "fieldType", fieldType)));

            assertOneAnswerLink(send(parameters, Map.of("signingSecret", "secret")));
        }
    }

    private static void assertOneAnswerLink(List<Map<String, Object>> blocks) {
        assertThat(blocks).hasSize(2);
        assertThat(blocks.get(1)
            .get("elements")).isEqualTo(
                List.of(
                    Map.of(
                        "type", "button", "text", Map.of("type", "plain_text", "text", "Answer"), "style",
                        "primary", "url", FORM_URL)));
    }

    private static Map<String, Object> formParameters(String requestKind) {
        Map<String, Object> parameters = new HashMap<>(
            Map.of(
                "channel", "C1", ApprovalChannelFunction.FORM_DESCRIPTION, "Send the report", "inputs",
                List.of(
                    Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false))));

        if (requestKind != null) {
            parameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        return parameters;
    }

    private record Delivery(Map<String, Object> content, Object result) {

        private List<Map<String, Object>> blocks() {
            return (List<Map<String, Object>>) content.get("blocks");
        }
    }

    private record LoggedDelivery(Delivery delivery, List<String> warnings) {
    }
}
