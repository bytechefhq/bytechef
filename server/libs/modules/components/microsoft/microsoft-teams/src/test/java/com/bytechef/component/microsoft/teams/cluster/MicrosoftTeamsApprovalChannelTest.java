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

package com.bytechef.component.microsoft.teams.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsApprovalChannelTest {

    private static final String CHANNEL_ID = "19:c@thread.tacv2";
    private static final String CHAT_ID = "19:abc@unq.gbl.spaces";
    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    @Test
    void testChannelDestinationPostsToTheChannel() {
        Sent sent = send(channelParameters(null, List.of()), FORM_URL);

        assertThat(sent.paths).containsExactly("/teams/T1/channels/" + CHANNEL_ID + "/messages");
    }

    @Test
    void testChatDestinationPostsToTheChat() {
        Map<String, Object> parameters = new HashMap<>(
            Map.of("destination", "CHAT", "chatId", CHAT_ID, "inputs", List.of()));

        Sent sent = send(parameters, FORM_URL);

        assertThat(sent.paths).containsExactly("/chats/" + CHAT_ID + "/messages");
    }

    @Test
    void testMessageIsHtml() {
        Sent sent = send(channelParameters(null, List.of()), FORM_URL);

        assertThat(sent.contentType).isEqualTo("html");
    }

    @Test
    void testApprovalHasApproveAndDiscardLinks() {
        String content = send(channelParameters(null, List.of()), FORM_URL).content;

        assertThat(content).contains("href=\"" + FORM_URL + "?approved=true\">Approve</a>")
            .contains("href=\"" + FORM_URL + "?approved=false\">Discard</a>");
    }

    @Test
    void testApprovalWithoutAListKeepsItsMessage() {
        String content = send(channelParameters(null, List.of()), FORM_URL).content;

        assertThat(content).isEqualTo(
            "You have a new request.<br><a href=\"" + FORM_URL + "?approved=true\">Approve</a> | <a href=\"" +
                FORM_URL + "?approved=false\">Discard</a>");
    }

    @Test
    void testRestrictedApprovalHasOnlyTheFormLink() {
        Map<String, Object> parameters = channelParameters(null, List.of());

        parameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
        parameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, List.of("SLACK"));

        String content = send(parameters, FORM_URL).content;

        assertThat(content).isEqualTo(
            "You have a new request.<br><a href=\"" + FORM_URL + "\">Open Approval Form</a>");
    }

    @Test
    void testApprovalLinksAppendToAnExistingQuery() {
        String content = send(channelParameters(null, List.of()), FORM_URL + "?token=a&b=c").content;

        assertThat(content).contains("href=\"" + FORM_URL + "?token=a&amp;b=c&amp;approved=true\"")
            .contains("href=\"" + FORM_URL + "?token=a&amp;b=c&amp;approved=false\"");
    }

    @Test
    void testQuestionSaysAnswer() {
        String content = send(channelParameters("QUESTION", ONE_INPUT), FORM_URL).content;

        assertThat(content).contains(">Answer</a>")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testFormSaysAnswer() {
        String content = send(channelParameters("FORM", ONE_INPUT), FORM_URL).content;

        assertThat(content).contains(">Answer</a>")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testQuestionOrFormWithoutInputsHasNoApprovalLinks() {
        assertThat(send(channelParameters("QUESTION", List.of()), FORM_URL).content).contains(">Answer</a>")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
        assertThat(send(channelParameters("FORM", List.of()), FORM_URL).content).contains(">Answer</a>")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testApprovalWithInputsSaysOpenApprovalForm() {
        String content = send(channelParameters(null, ONE_INPUT), FORM_URL).content;

        assertThat(content).contains(">Open Approval Form</a>")
            .doesNotContain("Approve</a>")
            .doesNotContain("Discard");
    }

    @Test
    void testTextIsEscaped() {
        Map<String, Object> parameters = channelParameters(null, List.of());

        parameters.put(ApprovalChannelFunction.FORM_TITLE, "<b>Pay</b> \"now\"");
        parameters.put(ApprovalChannelFunction.FORM_DESCRIPTION, "Tom & Jerry's\nsecond line");
        parameters.put(ApprovalChannelFunction.EXPIRES_AT, "<soon>");

        String content = send(parameters, FORM_URL).content;

        assertThat(content).contains("<b>&lt;b&gt;Pay&lt;/b&gt; &quot;now&quot;</b>")
            .contains("Tom &amp; Jerry&#39;s<br>second line")
            .contains("Expires: &lt;soon&gt;")
            .doesNotContain("<b>Pay</b>");
    }

    @Test
    void testLongDescriptionIsShortenedBelowTheMessageLimit() {
        Map<String, Object> parameters = channelParameters(null, ONE_INPUT);

        parameters.put(ApprovalChannelFunction.FORM_DESCRIPTION, "\"".repeat(30_000));

        String content = send(parameters, FORM_URL).content;

        assertThat(content.getBytes(StandardCharsets.UTF_8)).hasSizeLessThan(80_000);
        assertThat(content).contains("This request is shortened. Read all of it before you decide: " + FORM_URL)
            .endsWith(">Open Approval Form</a>");
    }

    @Test
    void testTheUrlInTheLinkIsEscaped() {
        String content = send(channelParameters("QUESTION", ONE_INPUT), "https://example.com/a\"><script>").content;

        assertThat(content).contains("href=\"https://example.com/a&quot;&gt;&lt;script&gt;\"")
            .doesNotContain("<script>");
    }

    @Test
    void testLinksOnlyOpenTheFormPage() {
        for (String requestKind : new String[] {
            null, "QUESTION", "FORM"
        }) {
            String content = send(channelParameters(requestKind, ONE_INPUT), FORM_URL).content;

            assertThat(content).doesNotContain("/job/resume/")
                .doesNotContain("/approvals/");
        }
    }

    @Test
    void testMissingPublicAddressGivesAMessageWithoutALink() {
        String content = send(channelParameters(null, List.of()), "").content;

        assertThat(content).contains("The approval form link is unavailable because no public URL is configured.")
            .doesNotContain("<a ");
    }

    @Test
    void testMissingPublicAddressForAQuestionSaysTheLinkToAnswerIsUnavailable() {
        String content = send(channelParameters("QUESTION", ONE_INPUT), null).content;

        assertThat(content).contains("The link to answer is unavailable because no public URL is configured.")
            .doesNotContain("<a ");
    }

    @Test
    void testEscapeHtml() {
        assertThat(MicrosoftTeamsApprovalChannel.escapeHtml("&<>\"'")).isEqualTo("&amp;&lt;&gt;&quot;&#39;");
    }

    private static Map<String, Object> channelParameters(String requestKind, List<Map<String, Object>> inputs) {
        Map<String, Object> parameters = new HashMap<>(
            Map.of("destination", "CHANNEL", "teamId", "T1", "channelId", CHANNEL_ID, "inputs", inputs));

        if (requestKind != null) {
            parameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        return parameters;
    }

    @SuppressWarnings("unchecked")
    private static Sent send(Map<String, Object> inputParameters, String formUrl) {
        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http http = mock(Http.class);
        Http.Executor executor = mock(Http.Executor.class);
        List<String> paths = new ArrayList<>();

        when(http.post(any())).thenAnswer(
            invocation -> {
                paths.add(invocation.getArgument(0));

                return executor;
            });
        when(context.http(any())).thenAnswer(
            invocation -> {
                ((ContextFunction<Http, Http.Executor>) invocation.getArgument(0)).apply(http);

                return executor;
            });
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);

        MicrosoftTeamsApprovalChannel.perform(
            MockParametersFactory.create(inputParameters), MockParametersFactory.create(Map.of()), formUrl, context);

        Map<String, ?> content = (Map<String, ?>) bodyArgumentCaptor.getValue()
            .getContent();
        Map<String, Object> body = (Map<String, Object>) content.get("body");

        return new Sent(paths, (String) body.get("contentType"), (String) body.get("content"));
    }

    private record Sent(List<String> paths, String contentType, String content) {
    }
}
