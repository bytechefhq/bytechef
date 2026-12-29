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

package com.bytechef.messaging.commons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ApprovalMessageUtilsTest {

    private static final String FORM_URL = "https://example.com/approval/abc";

    @Test
    void testOnlyAListWithTheOwnPlaceAndNoByteChefAccountRefusesALink() {
        Parameters slackParameters = restrictedParameters(Map.of("respondentPlaces", List.of("SLACK", "TELEGRAM")));

        assertThatThrownBy(() -> ApprovalMessageUtils.checkLinkOnly(slackParameters, "SLACK", "Slack"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a ByteChef " +
                    "account, which can answer on the page.");

        Parameters byteChefParameters = restrictedParameters(Map.of("respondentPlaces", List.of("SLACK", "BYTECHEF")));

        List<Parameters> acceptedParameters = List.of(
            byteChefParameters, restrictedParameters(Map.of()), MockParametersFactory.create(Map.of()));

        for (Parameters parameters : acceptedParameters) {
            assertThatCode(() -> ApprovalMessageUtils.checkLinkOnly(parameters, "SLACK", "Slack"))
                .doesNotThrowAnyException();
        }

        assertThatCode(() -> ApprovalMessageUtils.checkLinkOnly(slackParameters, "DISCORD", "Discord"))
            .doesNotThrowAnyException();
    }

    private static Parameters restrictedParameters(Map<String, Object> parameters) {
        Map<String, Object> restrictedParameters = new HashMap<>(parameters);

        restrictedParameters.put("respondentsRestricted", true);

        return MockParametersFactory.create(restrictedParameters);
    }

    @Test
    void testShortDescriptionIsUnchanged() {
        assertThat(ApprovalMessageUtils.shortenDescription("Send the report", 200, FORM_URL))
            .isEqualTo("Send the report");
    }

    @Test
    void testLongDescriptionIsShortenedAndLinksTheWholeRequest() {
        String description = ApprovalMessageUtils.shortenDescription("word ".repeat(100), 200, FORM_URL);

        assertThat(description).hasSizeLessThanOrEqualTo(200)
            .startsWith("word word")
            .endsWith("word...\n\nThis request is shortened. Read all of it before you decide: " + FORM_URL);
    }

    @Test
    void testLongDescriptionWithoutFormUrlStillSaysThatItIsShortened() {
        String description = ApprovalMessageUtils.shortenDescription("word ".repeat(100), 200, null);

        assertThat(description).hasSizeLessThanOrEqualTo(200)
            .endsWith("word...\n\nThis request is shortened.");
    }

    @Test
    void testAFormUrlThatWouldFillTheMessageIsLeftOut() {
        String formUrl = FORM_URL + "a".repeat(300);

        String description = ApprovalMessageUtils.shortenDescription("word ".repeat(100), 200, formUrl);

        assertThat(description).hasSizeLessThanOrEqualTo(200)
            .startsWith("word word")
            .endsWith("word...\n\nThis request is shortened.");
    }

    @Test
    void testLongTitleIsShortened() {
        assertThat(ApprovalMessageUtils.shortenTitle("Approve the report")).isEqualTo("Approve the report");
        assertThat(ApprovalMessageUtils.shortenTitle("word ".repeat(100))).hasSizeLessThanOrEqualTo(150)
            .endsWith("word...");
    }

    @Test
    void testTextAsksForTheDecisionWithLinks() {
        assertThat(ApprovalMessageUtils.buildText("Report", "Send it", "2026-12-31", FORM_URL, false, 1_000)).isEqualTo(
            "Report\nSend it\nExpires: 2026-12-31\n\nApprove: " + FORM_URL + "?approved=true\nDiscard: " + FORM_URL +
                "?approved=false");
    }

    @Test
    void testTextOfARequestWithInputsLinksTheForm() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, FORM_URL, true, 1_000))
            .isEqualTo("You have a new approval request.\n\nReview and respond: " + FORM_URL);
    }

    @Test
    void testTextWithoutAFormUrlSaysThatTheLinkIsUnavailable() {
        assertThat(ApprovalMessageUtils.buildText("Report", " ", null, " ", false, 1_000)).isEqualTo(
            "Report\n\nThe approval form link is unavailable because no public URL is configured.");
    }

    @Test
    void testLongTextIsShortenedAndKeepsTheLinks() {
        String text = ApprovalMessageUtils.buildText(
            "title ".repeat(100), "word ".repeat(1_000), "2026-12-31", FORM_URL, false, 1_000);

        assertThat(text).hasSizeBetween(900, 1_000)
            .contains("This request is shortened. Read all of it before you decide: " + FORM_URL)
            .contains("Expires: 2026-12-31")
            .endsWith("Discard: " + FORM_URL + "?approved=false");
    }

    @Test
    void testTextKeepsTheLinksWhenTheyAloneFillTheMessage() {
        String formUrl = FORM_URL + "a".repeat(600);

        assertThat(ApprovalMessageUtils.buildText("Report", "word ".repeat(1_000), null, formUrl, false, 1_000))
            .contains("This request is shortened.")
            .endsWith("Discard: " + formUrl + "?approved=false");
    }

    @Test
    void testQuestionLinkSaysAnswer() {
        assertThat(ApprovalMessageUtils.formLinkLabel("QUESTION")).isEqualTo("Answer");
    }

    @Test
    void testFormLinkSaysAnswer() {
        assertThat(ApprovalMessageUtils.formLinkLabel("FORM")).isEqualTo("Answer");
    }

    @Test
    void testApprovalLinkKeepsItsLabel() {
        assertThat(ApprovalMessageUtils.formLinkLabel(null)).isEqualTo("Open Approval Form");
        assertThat(ApprovalMessageUtils.formLinkLabel("APPROVAL")).isEqualTo("Open Approval Form");
    }

    @Test
    void testQuestionTextEndsWithAnswer() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, "https://x/f", true, 1_600, "QUESTION"))
            .endsWith("\nAnswer: https://x/f");
    }

    @Test
    void testFormTextEndsWithAnswer() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, "https://x/f", true, 1_600, "FORM"))
            .endsWith("\nAnswer: https://x/f");
    }

    @Test
    void testApprovalTextKeepsReviewAndRespond() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, "https://x/f", true, 1_600, null))
            .endsWith("\nReview and respond: https://x/f");
    }

    @Test
    void testFormWithoutInputsAsksToAnswerNotToApprove() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, "https://x/f", false, 1_600, "FORM"))
            .endsWith("\nAnswer: https://x/f")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testMissingUrlOfAnAnswerRequestDoesNotMentionApproval() {
        assertThat(ApprovalMessageUtils.buildText("Report", null, null, null, false, 1_600, "QUESTION"))
            .endsWith("\nThe link to answer is unavailable because no public URL is configured.")
            .doesNotContainIgnoringCase("approval");
        assertThat(ApprovalMessageUtils.buildText(null, null, null, " ", false, 1_600, "FORM"))
            .endsWith("\nThe link to answer is unavailable because no public URL is configured.");
    }

    @Test
    void testRestrictedRequestNeedsTheSecretOfTheConnection() {
        for (String secret : Arrays.asList(null, "", " ")) {
            assertThatThrownBy(() -> ApprovalMessageUtils.checkRespondents(true, secret, "the Signing Secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(
                    "Who Can Answer needs the Signing Secret on this connection, so the people on the list can be " +
                        "recognized.");
            assertThatCode(() -> ApprovalMessageUtils.checkRespondents(false, secret, "the Signing Secret"))
                .doesNotThrowAnyException();
        }

        assertThatCode(() -> ApprovalMessageUtils.checkRespondents(true, "secret", "the Signing Secret"))
            .doesNotThrowAnyException();
    }

    @Test
    void testUnavailableLinkTextFollowsTheRequestKind() {
        assertThat(ApprovalMessageUtils.unavailableLinkText("QUESTION"))
            .isEqualTo("The link to answer is unavailable because no public URL is configured.");
        assertThat(ApprovalMessageUtils.unavailableLinkText("FORM"))
            .isEqualTo("The link to answer is unavailable because no public URL is configured.");
        assertThat(ApprovalMessageUtils.unavailableLinkText(null))
            .isEqualTo("The approval form link is unavailable because no public URL is configured.");
    }

    @Test
    void testLinkIntroTextFollowsTheRequestKind() {
        assertThat(ApprovalMessageUtils.linkIntroText("QUESTION")).isEqualTo("Answer using the link below:");
        assertThat(ApprovalMessageUtils.linkIntroText("FORM")).isEqualTo("Answer using the link below:");
        assertThat(ApprovalMessageUtils.linkIntroText(null))
            .isEqualTo("Please review and respond using the link below:");
    }

    @Test
    void testMissingUrlOfAnApprovalKeepsItsText() {
        assertThat(ApprovalMessageUtils.buildText(null, null, null, null, false, 1_600, null))
            .endsWith("\nThe approval form link is unavailable because no public URL is configured.");
    }
}
