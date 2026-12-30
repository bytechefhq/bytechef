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

package com.bytechef.component.wait.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ArrayProperty;
import com.bytechef.component.definition.Property.IntegerProperty;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.definition.BaseProperty.BaseValueProperty;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ApprovalFormOutputs;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WaitAskAndWaitActionTest {

    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com/api", "abc", "https://example.com/api/job/resume/abc",
        "https://example.com/api/resume/abc");

    private static final Map<String, Object> ANSWER_FIELD = Map.of(
        "fieldName", "answer", "fieldLabel", "Answer", "fieldType", 5, "required", true);

    private static final Parameters EMPTY_PARAMETERS = ParametersFactory.create(Map.of());

    private static final String LINK_ONLY_MESSAGE =
        "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a ByteChef account, "
            +
            "which can answer on the page.";
    private static final List<Map<String, String>> RESPONDENTS = List.of(
        Map.of("place", "SLACK", "id", "U1ABC", "name", "Ana"), Map.of("place", "BYTECHEF", "id", "ana@example.com"));

    private static final Parameters SLACK_EXTENSIONS = ParametersFactory.create(
        Map.of(
            "clusterElements",
            Map.of(
                "approvalChannels",
                List.of(Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel")))));

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);

    private ActionContextAware context;

    @Test
    void testAsksAndPauses() throws Exception {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true));

        perform(
            Map.of("title", "Refund", "question", "Why do you want a refund?", "inputs", inputs), SLACK_EXTENSIONS,
            false);

        Map<String, Object> channelInputParameters = captureChannelInputParameters();

        assertThat(channelInputParameters)
            .containsEntry("requestKind", "FORM")
            .containsEntry("formTitle", "Refund")
            .containsEntry("formDescription", "Why do you want a refund?")
            .containsEntry("inputs", inputs)
            .containsEntry("resumeId", APPROVAL_LINKS.resumeId());

        Map<String, Object> continueParameters = getContinueParameters(captureSuspend());

        assertThat(continueParameters)
            .containsEntry(MetadataConstants.DELIVERED_CHANNELS, List.of("slack"))
            .containsEntry(MetadataConstants.QUESTION_RESUME, true)
            .containsEntry("formUrl", APPROVAL_LINKS.formUrl())
            .doesNotContainKey(MetadataConstants.APPROVAL_RESUME);
        assertThat(getFormParameters(continueParameters))
            .containsEntry("formTitle", "Refund")
            .containsEntry("formDescription", "Why do you want a refund?")
            .containsEntry("inputs", inputs)
            .containsEntry("requestKind", "FORM");
    }

    @Test
    void testDefaultFormIsOneRequiredTextBox() throws Exception {
        perform(Map.of("question", "What is your favourite colour?"), SLACK_EXTENSIONS, false);

        assertThat(captureChannelInputParameters())
            .containsEntry("inputs", List.of(ANSWER_FIELD))
            .containsEntry("formTitle", "A question for you");
        assertThat(getFormParameters(getContinueParameters(captureSuspend())))
            .containsEntry("inputs", List.of(ANSWER_FIELD));
    }

    @Test
    void testFileFieldIsRefused() {
        List<Map<String, Object>> inputs = List.of(Map.of("fieldName", "contract", "fieldType", 4));

        assertThatThrownBy(() -> perform(Map.of("question", "Send the contract", "inputs", inputs), SLACK_EXTENSIONS,
            false))
                .hasMessage("A form cannot ask for a file.");

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testCustomHtmlAloneGetsTheAnswerField() throws Exception {
        Map<String, Object> customHtml = Map.of("fieldType", 12, "defaultValue", "<b>Read this first</b>");

        perform(Map.of("question", "Agreed?", "inputs", List.of(customHtml)), SLACK_EXTENSIONS, false);

        assertThat(getFormParameters(getContinueParameters(captureSuspend())))
            .containsEntry("inputs", List.of(customHtml, ANSWER_FIELD));

        ResumeResponse resumeResponse = resumePerform(
            Map.of("question", "Agreed?", "inputs", List.of(customHtml)), Map.of("answer", "Yes"));

        assertThat(resumeResponse)
            .containsEntry("answered", true)
            .containsEntry("answer", "Yes");
    }

    @Test
    void testFileTypeIsNotOffered() {
        ModifiableActionDefinition actionDefinition = WaitAskAndWaitAction.of(clusterElementDefinitionService);

        ArrayProperty inputsProperty = (ArrayProperty) actionDefinition.getProperties()
            .stream()
            .filter(property -> "inputs".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        assertThat(getFieldTypeValues(inputsProperty))
            .contains(1, 5, 6, 12)
            .doesNotContain(4);
        assertThat(getFieldTypeValues(ApprovalFormOutputs.inputsProperty(true))).contains(4);
    }

    @Test
    void testReservedFieldNameIsRefused() {
        for (String fieldName : List.of("answered", "answeredBy", "approved", "approvedBy")) {
            List<Map<String, Object>> inputs = List.of(Map.of("fieldName", fieldName, "fieldType", 6));

            assertThatThrownBy(() -> perform(Map.of("question", "Who?", "inputs", inputs), SLACK_EXTENSIONS, false))
                .hasMessage("A form field may not be named 'answered', 'answeredBy', 'approved' or 'approvedBy'.");
        }

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testEveryChannelFailingFailsTheStep() {
        RuntimeException slackException = new RuntimeException("channel_not_found");
        RuntimeException discordException = new RuntimeException("missing_access");

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(slackException);
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("discord"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(discordException);

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel"),
                        Map.of(
                            "name", "discord_1", "parameters", Map.of(), "type", "discord/v1/approvalChannel")))));

        assertThatThrownBy(() -> perform(Map.of("question", "Ready?"), extensions, false))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("None of the 2 channels could deliver the question.")
            .hasCause(discordException);

        verify(context(), never()).suspend(any(Suspend.class));
    }

    @Test
    void testADisabledOnlyChannelFailsTheStepWithItsText() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(componentDisabledException);

        assertThatThrownBy(() -> perform(Map.of("question", "Ready?"), SLACK_EXTENSIONS, false))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("None of the 1 channels could deliver the question. " + message);

        verify(context(), never()).suspend(any(Suspend.class));
    }

    @Test
    void testALinkThatNobodyOnTheListCanAnswerFailsTheStep() throws Exception {
        refuseALinkWithoutAByteChefAccount();

        List<Map<String, String>> slackRespondents = List.of(Map.of("place", "SLACK", "id", "U1"));

        assertThatThrownBy(
            () -> perform(Map.of("question", "Ready?", "respondents", slackRespondents), SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage(LINK_ONLY_MESSAGE);

        verify(context(), never()).suspend(any(Suspend.class));

        context = null;

        perform(Map.of("question", "Ready?", "respondents", RESPONDENTS), SLACK_EXTENSIONS, false);

        verify(context()).suspend(any(Suspend.class));
    }

    @Test
    void testOnlyAChannelNobodyOnTheListAnswersThroughDeliveringFailsTheStep() throws Exception {
        RuntimeException slackException = new RuntimeException("channel_not_found");

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(slackException);

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/slack"),
                        Map.of("name", "email_1", "parameters", Map.of(), "type", "email/v1/email")))));

        List<Map<String, String>> slackRespondents = List.of(Map.of("place", "SLACK", "id", "U1"));

        assertThatThrownBy(
            () -> perform(Map.of("question", "Ready?", "respondents", slackRespondents), extensions, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(
                    "The request was sent, but nobody on the Who Can Answer list can answer through the channels " +
                        "that delivered it.")
                .hasCause(slackException);

        verify(context(), never()).suspend(any(Suspend.class));

        context = null;

        List<Map<String, String>> respondents = List.of(
            Map.of("place", "SLACK", "id", "U1"), Map.of("place", "BYTECHEF", "id", "ana@example.com"));

        perform(Map.of("question", "Ready?", "respondents", respondents), extensions, false);

        verify(context()).suspend(any(Suspend.class));
    }

    @Test
    void testListIsStoredWithThePausedRun() throws Exception {
        perform(Map.of("question", "Ready?", "respondents", RESPONDENTS), SLACK_EXTENSIONS, false);

        Map<String, Object> continueParameters = getContinueParameters(captureSuspend());

        assertThat(continueParameters)
            .containsEntry(MetadataConstants.RESPONDENTS, RESPONDENTS)
            .containsEntry(MetadataConstants.RESPONDENT_CONNECTION_IDS, List.of(10L));
        assertThat(getFormParameters(continueParameters))
            .doesNotContainKeys("respondents", "respondentConnectionIds", "respondentPlaces", "respondentsRestricted");
    }

    @Test
    void testConnectionsAreStoredInAnEditorRun() throws Exception {
        perform(Map.of("question", "Ready?", "respondents", RESPONDENTS), SLACK_EXTENSIONS, true);

        assertThat(getContinueParameters(captureSuspend()))
            .containsEntry(MetadataConstants.RESPONDENT_CONNECTION_IDS, List.of(10L));
    }

    @Test
    void testRestrictedFlagReachesTheChannel() throws Exception {
        perform(Map.of("question", "Ready?", "respondents", RESPONDENTS), SLACK_EXTENSIONS, false);

        assertThat(captureChannelInputParameters())
            .containsEntry("respondentPlaces", List.of("SLACK", "BYTECHEF"))
            .containsEntry("respondentsRestricted", true)
            .doesNotContainKeys("respondents", "respondentConnectionIds");
    }

    @Test
    void testNoListBehavesAsBefore() throws Exception {
        perform(Map.of("question", "Ready?"), SLACK_EXTENSIONS, false);

        assertThat(captureChannelInputParameters()).doesNotContainKeys(
            "respondents", "respondentPlaces", "respondentsRestricted");
        assertThat(getContinueParameters(captureSuspend()))
            .doesNotContainKeys(MetadataConstants.RESPONDENTS, MetadataConstants.RESPONDENT_CONNECTION_IDS);
    }

    @Test
    void testEmptyListFailsBeforeAsking() {
        assertThatThrownBy(
            () -> perform(Map.of("question", "Ready?", "respondents", List.of()), SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Who Can Answer lists nobody, so nobody could answer.");

        verifyNothingSentAndNoSuspend();
        verify(context(), never()).getApprovalLinks(any());
    }

    @Test
    void testExpressionThatEvaluatesToNullFailsBeforeAsking() {
        Map<String, Object> lookupOutput = new HashMap<>();

        lookupOutput.put("people", null);

        Map<String, Object> disabledLookupContext = new HashMap<>();

        disabledLookupContext.put("lookup_1", null);
        disabledLookupContext.put(Evaluator.DISABLED_TASK_NAMES, List.of("lookup_1"));

        List<Map<String, Object>> evaluationContexts = List.of(
            Map.of("lookup_1", lookupOutput), disabledLookupContext);

        for (Map<String, Object> evaluationContext : evaluationContexts) {
            Map<String, ?> inputParameters = evaluate(
                Map.of("question", "Ready?", "respondents", "${lookup_1.people}"), evaluationContext);

            assertThat(inputParameters).containsEntry("respondents", null);
            assertThatThrownBy(() -> perform(inputParameters, SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Who Can Answer lists nobody, so nobody could answer.");
        }

        verifyNothingSentAndNoSuspend();
        verify(context(), never()).getApprovalLinks(any());
    }

    @Test
    void testAbsentListStaysAbsentAfterEvaluation() throws Exception {
        Map<String, ?> inputParameters = evaluate(
            Map.of("question", "${trigger_1.text}"), Map.of("trigger_1", Map.of("text", "Ready?")));

        assertThat(inputParameters).doesNotContainKey("respondents");

        perform(inputParameters, SLACK_EXTENSIONS, false);

        assertThat(captureChannelInputParameters()).doesNotContainKeys(
            "respondents", "respondentPlaces", "respondentsRestricted");
        assertThat(getContinueParameters(captureSuspend()))
            .doesNotContainKeys(MetadataConstants.RESPONDENTS, MetadataConstants.RESPONDENT_CONNECTION_IDS);
    }

    @Test
    void testUnreachableListFailsBeforeAsking() {
        List<Map<String, String>> respondents = List.of(Map.of("place", "TELEGRAM", "id", "42"));

        assertThatThrownBy(
            () -> perform(Map.of("question", "Ready?", "respondents", respondents), SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                    "Nobody on the Who Can Answer list can answer through the chosen channels. Add a channel for one " +
                        "of them, or a ByteChef account, which can answer on the page.");

        verifyNothingSentAndNoSuspend();
        verify(context(), never()).getApprovalLinks(any());
    }

    @Test
    void testMalformedListFailsBeforeAsking() {
        List<Map<String, String>> respondents = List.of(Map.of("place", "SLACK", "id", " "));

        assertThatThrownBy(
            () -> perform(Map.of("question", "Ready?", "respondents", respondents), SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Who Can Answer has an entry without a known place or without an ID.");

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testWithoutLinksTheErrorNamesThePublicUrl() {
        assertThatThrownBy(this::performWithoutLinks)
            .hasMessage(
                "Cannot generate approval form URL. Ensure the server's public URL is configured and the workflow is " +
                    "running in a proper execution context.");

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testWithoutRunControlTheErrorNamesOnlyThatReason() {
        doThrow(new IllegalStateException("No control over the run")).when(context())
            .checkRunControl();

        assertThatThrownBy(this::performWithoutLinks).hasMessage("No control over the run");

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testNoChannelFailsTheStep() {
        assertThatThrownBy(() -> perform(Map.of("question", "Ready?"), EMPTY_PARAMETERS, false))
            .hasMessage("Add at least one channel to ask through.");

        verifyNothingSentAndNoSuspend();
    }

    @Test
    void testEditorRunSendsNothingAndShowsTheLink() throws Exception {
        perform(Map.of("question", "Ready?"), SLACK_EXTENSIONS, true);

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), anyString(), any(), any());

        assertThat(getContinueParameters(captureSuspend())).containsEntry("formUrl", APPROVAL_LINKS.formUrl());

        context = null;

        perform(Map.of("question", "Ready?"), EMPTY_PARAMETERS, true);

        assertThat(getContinueParameters(captureSuspend())).containsEntry("formUrl", APPROVAL_LINKS.formUrl());
    }

    @Test
    void testPausableTestRunShowsTheFormInTheChat() throws Exception {
        when(context().isPausableTestRun()).thenReturn(true);

        perform(Map.of("title", "Delivery", "question", "Why is it late?"), SLACK_EXTENSIONS, true);

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), anyString(), any(), any());
        verify(context(), never()).getApprovalLinks(any());

        Suspend suspend = captureSuspend();

        Map<String, Object> continueParameters = getContinueParameters(suspend);

        assertThat(continueParameters).containsOnlyKeys(MetadataConstants.TEST_RUN_INTERACTION);

        Map<?, ?> interaction = (Map<?, ?>) continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION);

        assertThat(interaction.get("type")).isEqualTo("approval_request");
        assertThat(interaction.get("requestKind")).isEqualTo("FORM");
        assertThat(interaction.get("formTitle")).isEqualTo("Delivery");
        assertThat(interaction.get("formDescription")).isEqualTo("Why is it late?");
        assertThat(interaction.get("inputs")).isEqualTo(List.of(ANSWER_FIELD));
        assertThat(interaction.get("expiresAt")).isEqualTo(String.valueOf(suspend.expiresAt()));
        assertThat((List<?>) interaction.get("channels")).hasSize(1);
    }

    @Test
    void testDefaultWaitIsOneDay() throws Exception {
        perform(Map.of("question", "Ready?"), SLACK_EXTENSIONS, false);

        Instant expectedExpiresAt = Instant.now()
            .plus(Duration.ofDays(1));

        Instant expiresAt = captureSuspend().expiresAt();

        assertThat(expiresAt).isBetween(
            expectedExpiresAt.minus(Duration.ofMinutes(1)), expectedExpiresAt.plus(Duration.ofMinutes(1)));
        assertThat(Instant.parse((String) captureChannelInputParameters().get("expiresAt"))).isEqualTo(expiresAt);
    }

    @Test
    void testAnswerIsTheOutput() throws Exception {
        ResumeResponse resumeResponse = resumePerform(
            Map.of("question", "Why?", "inputs", List.of(Map.of("fieldName", "reason", "fieldType", 6))),
            Map.of("reason", "ok", "answeredBy", "@ana"));

        assertThat(resumeResponse)
            .containsEntry("answered", true)
            .containsEntry("reason", "ok")
            .containsEntry("answeredBy", "@ana");
    }

    @Test
    void testExpiryGivesAnsweredFalse() throws Exception {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "reason", "fieldType", 6),
            Map.of("fieldName", "plans", "fieldType", 7, "multipleChoice", true),
            Map.of("fieldName", "amount", "fieldType", 9),
            Map.of("fieldName", "dueDate", "fieldType", 2));

        ResumeResponse resumeResponse = resumePerform(Map.of("question", "Why?", "inputs", inputs), Map.of());

        assertThat(resumeResponse)
            .containsEntry("answered", false)
            .containsEntry("answeredBy", "")
            .containsEntry("reason", "")
            .containsEntry("plans", List.of())
            .containsEntry("amount", null)
            .containsEntry("dueDate", null);
    }

    @Test
    void testEmptyAnswerToAFormOfOptionalFieldsIsAnswered() throws Exception {
        List<Map<String, Object>> inputs = List.of(Map.of("fieldName", "amount", "fieldType", 9));

        ResumeResponse resumeResponse = resumePerform(
            Map.of("question", "How much?", "inputs", inputs), Map.of("answered", true));

        assertThat(resumeResponse)
            .containsEntry("answered", true)
            .containsEntry("answeredBy", "")
            .containsEntry("amount", null);
    }

    @Test
    void testOutputTypes() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "amount", "fieldType", 9),
            Map.of("fieldName", "plans", "fieldType", 7, "multipleChoice", true));

        Map<String, BaseValueProperty<?>> properties = getOutputProperties(
            Map.of("question", "How much?", "inputs", inputs));

        assertThat(properties).containsOnlyKeys("answered", "answeredBy", "amount", "plans");
        assertThat(properties.get("answered")).isInstanceOf(Property.BooleanProperty.class);
        assertThat(properties.get("answeredBy")).isInstanceOf(Property.StringProperty.class);
        assertThat(properties.get("amount")).isInstanceOf(Property.NumberProperty.class);
        assertThat(properties.get("plans")).isInstanceOf(ArrayProperty.class);

        ArrayProperty plansProperty = (ArrayProperty) properties.get("plans");

        assertThat(plansProperty.getItems()
            .getFirst()).isInstanceOf(Property.StringProperty.class);
    }

    @Test
    void testTextOnlyFormPutsTheTextInAnswer() throws Exception {
        Map<String, BaseValueProperty<?>> properties = getOutputProperties(Map.of("question", "Favourite colour?"));

        assertThat(properties).containsOnlyKeys("answered", "answeredBy", "answer");
        assertThat(properties.get("answer")).isInstanceOf(Property.StringProperty.class);

        ResumeResponse resumeResponse =
            resumePerform(Map.of("question", "Favourite colour?"), Map.of("answer", "Blue"));

        assertThat(resumeResponse)
            .containsEntry("answered", true)
            .containsEntry("answer", "Blue")
            .containsEntry("answeredBy", "");
    }

    @Test
    void testWaitForUnitIsApplied() throws Exception {
        assertWaitsFor(Map.of("question", "Ready?", "waitFor", 30, "waitForUnit", "MINUTES"), Duration.ofMinutes(30));

        context = null;

        assertWaitsFor(Map.of("question", "Ready?", "waitFor", 2, "waitForUnit", "HOURS"), Duration.ofHours(2));
    }

    @Test
    void testWaitForBelowOneIsOne() throws Exception {
        assertWaitsFor(Map.of("question", "Ready?", "waitFor", 0, "waitForUnit", "HOURS"), Duration.ofHours(1));

        context = null;

        assertWaitsFor(Map.of("question", "Ready?", "waitFor", -5, "waitForUnit", "MINUTES"), Duration.ofMinutes(1));
    }

    @Test
    void testExpiryGivesCheckboxFalseAndHiddenFieldItsDefault() throws Exception {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "agreed", "fieldType", 1),
            Map.of("fieldName", "source", "fieldType", 13, "defaultValue", "website"));

        ResumeResponse resumeResponse = resumePerform(Map.of("question", "Agreed?", "inputs", inputs), Map.of());

        assertThat(resumeResponse)
            .containsEntry("answered", false)
            .containsEntry("agreed", false)
            .containsEntry("source", "website");
    }

    @Test
    void testCustomHtmlNamedAnswerGivesOneAnswerField() throws Exception {
        Map<String, Object> customHtml = Map.of("fieldName", "answer", "fieldType", 12, "defaultValue", "<b>Hi</b>");

        perform(Map.of("question", "Agreed?", "inputs", List.of(customHtml)), SLACK_EXTENSIONS, false);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> formInputs = (List<Map<String, Object>>) getFormParameters(
            getContinueParameters(captureSuspend())).get("inputs");

        assertThat(formInputs)
            .filteredOn(input -> "answer".equals(input.get("fieldName")))
            .containsExactly(ANSWER_FIELD);

        List<String> outputPropertyNames = getOutputPropertyNames(
            Map.of("question", "Agreed?", "inputs", List.of(customHtml)));

        assertThat(outputPropertyNames).containsExactly("answered", "answeredBy", "answer");
    }

    @Test
    void testStringFieldTypeIsRead() throws Exception {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "amount", "fieldType", "9"),
            Map.of("fieldName", "plans", "fieldType", "7", "multipleChoice", "true"));

        Map<String, BaseValueProperty<?>> properties = getOutputProperties(
            Map.of("question", "How much?", "inputs", inputs));

        assertThat(properties).containsOnlyKeys("answered", "answeredBy", "amount", "plans");
        assertThat(properties.get("amount")).isInstanceOf(Property.NumberProperty.class);
        assertThat(properties.get("plans")).isInstanceOf(ArrayProperty.class);

        ResumeResponse resumeResponse = resumePerform(
            Map.of("question", "How much?", "inputs", inputs), Map.of("amount", "7"));

        assertThat(resumeResponse).containsEntry("amount", 7L);

        assertThatThrownBy(() -> perform(
            Map.of("question", "Send it", "inputs", List.of(Map.of("fieldName", "contract", "fieldType", "4"))),
            SLACK_EXTENSIONS, false))
                .hasMessage("A form cannot ask for a file.");
    }

    @Test
    void testUnknownFieldTypeIsRefused() {
        for (Object fieldType : List.of(99, "abc")) {
            List<Map<String, Object>> inputs = List.of(Map.of("fieldName", "reason", "fieldType", fieldType));

            assertThatThrownBy(() -> perform(Map.of("question", "Why?", "inputs", inputs), SLACK_EXTENSIONS, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The form field 'reason' has an unknown field type: " + fieldType + ".");
        }

        verifyNothingSentAndNoSuspend();
    }

    private void assertWaitsFor(Map<String, Object> inputParameterMap, Duration duration) throws Exception {
        perform(inputParameterMap, SLACK_EXTENSIONS, false);

        Instant expectedExpiresAt = Instant.now()
            .plus(duration);

        assertThat(captureSuspend().expiresAt()).isBetween(
            expectedExpiresAt.minus(Duration.ofMinutes(1)), expectedExpiresAt.plus(Duration.ofSeconds(5)));
    }

    private static List<String> getOutputPropertyNames(Map<String, Object> inputParameterMap) {
        OutputResponse outputResponse = WaitAskAndWaitAction.output(
            ParametersFactory.create(inputParameterMap), EMPTY_PARAMETERS, mock(ActionContext.class));

        ObjectProperty outputSchema = (ObjectProperty) outputResponse.getOutputSchema();

        return outputSchema.getProperties()
            .stream()
            .map(Property::getName)
            .toList();
    }

    private ActionContextAware context() {
        if (context == null) {
            context = mock(ActionContextAware.class);
        }

        return context;
    }

    private void refuseALinkWithoutAByteChefAccount() {
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    Map<String, ?> channelInputParameters = invocation.getArgument(3);

                    List<?> places = (List<?>) channelInputParameters.get(ApprovalChannelFunction.RESPONDENT_PLACES);

                    if (places != null && !places.contains("BYTECHEF")) {
                        throw new IllegalStateException(LINK_ONLY_MESSAGE);
                    }

                    return null;
                });
    }

    private static Map<String, ?> evaluate(Map<String, ?> parameters, Map<String, ?> evaluationContext) {
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of("name", "askAndWait_1", "type", "wait/v1/askAndWait", "parameters", parameters));

        return workflowTask.evaluateParameters(evaluationContext, SpelEvaluator.create());
    }

    private void performWithoutLinks() throws Exception {
        ModifiableActionDefinition actionDefinition = WaitAskAndWaitAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        performFunction.apply(
            ParametersFactory.create(Map.of("question", "Ready?")), Map.of(), SLACK_EXTENSIONS, context());
    }

    private void perform(Map<String, ?> inputParameterMap, Parameters extensions, boolean editorEnvironment)
        throws Exception {

        ModifiableActionDefinition actionDefinition = WaitAskAndWaitAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware actionContextAware = context();

        when(actionContextAware.isEditorEnvironment()).thenReturn(editorEnvironment);
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        performFunction.apply(
            ParametersFactory.create(inputParameterMap),
            Map.of("slack_1", new ComponentConnection("slack", 1, 10L, Map.of(), null)), extensions,
            actionContextAware);
    }

    private ResumeResponse resumePerform(Map<String, Object> inputParameterMap, Map<String, Object> data)
        throws Exception {

        ModifiableActionDefinition actionDefinition = WaitAskAndWaitAction.of(clusterElementDefinitionService);

        ResumePerformFunction resumePerformFunction = (ResumePerformFunction) actionDefinition.getResumePerform()
            .orElseThrow();

        return resumePerformFunction.apply(
            ParametersFactory.create(inputParameterMap), EMPTY_PARAMETERS, EMPTY_PARAMETERS,
            ParametersFactory.create(data), mock(ActionContext.class));
    }

    private static Map<String, BaseValueProperty<?>> getOutputProperties(Map<String, Object> inputParameterMap) {
        OutputResponse outputResponse = WaitAskAndWaitAction.output(
            ParametersFactory.create(inputParameterMap), EMPTY_PARAMETERS, mock(ActionContext.class));

        ObjectProperty outputSchema = (ObjectProperty) outputResponse.getOutputSchema();

        return outputSchema.getProperties()
            .stream()
            .collect(
                Collectors.toMap(
                    Property::getName, property -> (BaseValueProperty<?>) property, (first, second) -> first,
                    LinkedHashMap::new));
    }

    private static List<Integer> getFieldTypeValues(ArrayProperty inputsProperty) {
        ObjectProperty itemProperty = (ObjectProperty) inputsProperty.getItems()
            .getFirst();

        IntegerProperty fieldTypeProperty = (IntegerProperty) itemProperty.getProperties()
            .stream()
            .filter(property -> "fieldType".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        return fieldTypeProperty.getOptions()
            .stream()
            .map(Option::getValue)
            .map(value -> ((Number) value).intValue())
            .toList();
    }

    private Map<String, Object> captureChannelInputParameters() {
        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(),
            eq(APPROVAL_LINKS.formUrl()), any(), any());

        return channelInputParametersArgumentCaptor.getValue();
    }

    private Suspend captureSuspend() {
        ArgumentCaptor<Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(context()).suspend(suspendArgumentCaptor.capture());

        return suspendArgumentCaptor.getValue();
    }

    private static Map<String, Object> getContinueParameters(Suspend suspend) {
        return new HashMap<>(suspend.continueParameters());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getFormParameters(Map<String, Object> continueParameters) {
        return new HashMap<>((Map<String, ?>) continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS));
    }

    private void verifyNothingSentAndNoSuspend() {
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), anyString(), any(), any());
        verify(context(), never()).suspend(any(Suspend.class));
    }
}
