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

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Property.ControlType.TEXT_AREA;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_FORM;
import static com.bytechef.component.wait.constant.WaitConstants.ANSWER;
import static com.bytechef.component.wait.constant.WaitConstants.ANSWERED;
import static com.bytechef.component.wait.constant.WaitConstants.ANSWERED_BY;
import static com.bytechef.component.wait.constant.WaitConstants.QUESTION;
import static com.bytechef.component.wait.constant.WaitConstants.TITLE;
import static com.bytechef.component.wait.constant.WaitConstants.WAIT_FOR;
import static com.bytechef.component.wait.constant.WaitConstants.WAIT_FOR_UNIT;
import static com.bytechef.platform.component.definition.ApprovalFormOutputs.FIELD_LABEL;
import static com.bytechef.platform.component.definition.ApprovalFormOutputs.FIELD_NAME;
import static com.bytechef.platform.component.definition.ApprovalFormOutputs.FIELD_TYPE;
import static com.bytechef.platform.component.definition.ApprovalFormOutputs.REQUIRED;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.platform.ai.approval.ApprovalChannelDescriptions;
import com.bytechef.platform.ai.tool.TestRunInteractions;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveryResult;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ApprovalFormInputs;
import com.bytechef.platform.component.definition.ApprovalFormOutputs;
import com.bytechef.platform.component.definition.FieldType;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.WaitComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class WaitAskAndWaitAction {

    private static final String APPROVED = "approved";
    private static final String APPROVED_BY = "approvedBy";
    private static final String DAYS = "DAYS";
    private static final String DEFAULT_TITLE = "A question for you";
    private static final String FORM_URL = "formUrl";
    private static final String HOURS = "HOURS";
    private static final String MINUTES = "MINUTES";
    private static final Set<String> RESERVED_FIELD_NAMES = Set.of(ANSWERED, ANSWERED_BY, APPROVED, APPROVED_BY);

    private final ClusterElementDefinitionService clusterElementDefinitionService;

    private WaitAskAndWaitAction(ClusterElementDefinitionService clusterElementDefinitionService) {
        this.clusterElementDefinitionService = clusterElementDefinitionService;
    }

    public static ModifiableActionDefinition of(ClusterElementDefinitionService clusterElementDefinitionService) {
        WaitAskAndWaitAction waitAskAndWaitAction = new WaitAskAndWaitAction(clusterElementDefinitionService);

        return action(WaitComponentDefinition.ASK_AND_WAIT)
            .title("Ask and Wait")
            .description(
                "Asks a person for values over the channels and pauses the workflow until they answer or the wait " +
                    "ends.")
            .properties(
                string(TITLE)
                    .label("Title")
                    .description("The heading of the question. Defaults to \"" + DEFAULT_TITLE + "\".")
                    .required(false),
                string(QUESTION)
                    .label("Question")
                    .description("The question shown on every channel.")
                    .controlType(TEXT_AREA)
                    .required(true),
                ApprovalFormOutputs.inputsProperty(false)
                    .description(
                        "The fields the person fills in. Without fields, the form has one required text box."),
                integer(WAIT_FOR)
                    .label("Wait For")
                    .description(
                        "How long to wait for an answer. When it passes, the workflow continues with answered set to " +
                            "false.")
                    .defaultValue(1)
                    .minValue(1)
                    .required(false),
                string(WAIT_FOR_UNIT)
                    .label("Wait For Unit")
                    .description("The time unit for the Wait For value.")
                    .options(
                        option("Minutes", MINUTES),
                        option("Hours", HOURS),
                        option("Days", DAYS))
                    .defaultValue(DAYS)
                    .required(false),
                Respondents.property())
            .output(WaitAskAndWaitAction::output)
            .help("", "https://docs.bytechef.io/reference/components/wait_v1#ask-and-wait")
            .perform((MultipleConnectionsPerformFunction) waitAskAndWaitAction::perform)
            .resumePerform(WaitAskAndWaitAction::resumePerform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    protected static OutputResponse output(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        List<ModifiableValueProperty<?, ?>> properties = new ArrayList<>();

        properties.add(bool(ANSWERED));
        properties.add(string(ANSWERED_BY));

        List<Map<String, ?>> answerableInputs = new ArrayList<>(
            getAnswerableInputs(toFormInputs(getInputs(inputParameters))));

        properties.addAll(ApprovalFormOutputs.fieldProperties(answerableInputs));

        return OutputResponse.of(object().properties(properties.toArray(new ModifiableValueProperty[0])));
    }

    private Object perform(
        Parameters inputParameters, Map<String, ComponentConnection> componentConnections, Parameters extensions,
        ActionContext context) {

        List<Map<String, Object>> inputs = getInputs(inputParameters);

        checkInputs(inputs);

        inputs = toFormInputs(inputs);

        List<ApprovalChannel> approvalChannels = getApprovalChannels(extensions, componentConnections);
        Optional<List<Respondent>> respondents = Respondents.read(inputParameters);

        respondents.ifPresent(
            respondentList -> Respondents.checkBeforeAsking(
                respondentList, approvalChannels.stream()
                    .map(ApprovalChannel::componentName)
                    .toList()));

        Instant expiresAt = getExpiresAt(inputParameters);

        ActionContextAware actionContextAware = (ActionContextAware) context;

        if (actionContextAware.isPausableTestRun()) {
            suspendTestRun(inputParameters, inputs, approvalChannels, expiresAt, actionContextAware);

            return null;
        }

        actionContextAware.checkRunControl();

        ApprovalLinks approvalLinks = actionContextAware.getApprovalLinks(expiresAt);

        if (approvalLinks == null) {
            throw new IllegalStateException(
                "Cannot generate approval form URL. Ensure the server's public URL is configured and the workflow is " +
                    "running in a proper execution context.");
        }

        String formTitle = getFormTitle(inputParameters);
        String question = inputParameters.getRequiredString(QUESTION);

        Map<String, Object> continueParameters = new HashMap<>();

        if (!actionContextAware.isEditorEnvironment()) {
            List<String> deliveredComponentNames = ask(
                approvalChannels, formTitle, question, inputs, expiresAt, respondents.orElse(null), approvalLinks,
                actionContextAware);

            continueParameters.put(MetadataConstants.DELIVERED_CHANNELS, deliveredComponentNames);
        }

        Map<String, Object> formParameters = new HashMap<>();

        formParameters.put(FORM_TITLE, formTitle);
        formParameters.put(FORM_DESCRIPTION, question);
        formParameters.put(INPUTS, inputs);
        formParameters.put(REQUEST_KIND, REQUEST_KIND_FORM);

        continueParameters.put(FORM_URL, approvalLinks.formUrl());
        continueParameters.put(MetadataConstants.APPROVAL_FORM_PARAMETERS, formParameters);
        continueParameters.put(MetadataConstants.QUESTION_RESUME, true);

        respondents.ifPresent(
            respondentList -> continueParameters.putAll(
                Respondents.toContinueParameters(
                    respondentList, approvalChannels.stream()
                        .map(ApprovalChannel::componentConnection)
                        .toList())));

        context.suspend(new Suspend(continueParameters, expiresAt));

        return null;
    }

    private void suspendTestRun(
        Parameters inputParameters, List<Map<String, Object>> inputs, List<ApprovalChannel> approvalChannels,
        Instant expiresAt, ActionContextAware actionContextAware) {

        Map<String, Object> interaction = TestRunInteractions.form(
            getFormTitle(inputParameters), inputParameters.getRequiredString(QUESTION), expiresAt,
            ApprovalChannelDescriptions.describeChannels(approvalChannels, clusterElementDefinitionService), inputs);

        actionContextAware.suspend(
            new Suspend(Map.of(MetadataConstants.TEST_RUN_INTERACTION, interaction), expiresAt));
    }

    private List<String> ask(
        List<ApprovalChannel> approvalChannels, String formTitle, String question, List<Map<String, Object>> inputs,
        Instant expiresAt, @Nullable List<Respondent> respondents, ApprovalLinks approvalLinks,
        ActionContextAware actionContextAware) {

        if (approvalChannels.isEmpty()) {
            throw new IllegalStateException("Add at least one channel to ask through.");
        }

        Map<String, Object> requestParameters = ApprovalChannelDeliveryUtils.toRequestParameters(
            formTitle, question, expiresAt, approvalLinks);

        requestParameters.put(INPUTS, inputs);
        requestParameters.put(REQUEST_KIND, REQUEST_KIND_FORM);
        requestParameters.putAll(Respondents.toRequestParameters(respondents));

        DeliveryResult deliveryResult = ApprovalChannelDeliveryUtils.deliverAll(
            approvalChannels, requestParameters, approvalLinks.formUrl(), 0, clusterElementDefinitionService,
            actionContextAware);

        if (!Respondents.canAnswerAfterDelivery(respondents, deliveryResult.deliveredComponentNames())) {
            String message = deliveryResult.deliveredCount() == 0
                ? "None of the " + approvalChannels.size() + " channels could deliver the question."
                : Respondents.NOBODY_REACHED_TEXT;

            throw new IllegalStateException(
                deliveryResult.describeFailure(message), deliveryResult.lastException());
        }

        return deliveryResult.deliveredComponentNames();
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static ResumeResponse resumePerform(
        Parameters inputParameters, Parameters connectionParameters, Parameters continueParameters, Parameters data,
        ActionContext context) {

        Map<String, Object> submittedData = new HashMap<>(data.toMap());

        boolean answered = Boolean.TRUE.equals(submittedData.remove(ANSWERED)) || !submittedData.isEmpty();

        List<Map<String, Object>> answerableInputs = getAnswerableInputs(
            getFormInputs(continueParameters, inputParameters));

        ApprovalFormInputs.Resolution resolution = ApprovalFormInputs.resolve(
            answerableInputs, answered ? submittedData : Map.of(), false);

        Map<String, Object> resolvedData = resolution.data();

        Map<String, Object> outputData = new HashMap<>();

        outputData.put(ANSWERED, answered);
        outputData.put(ANSWERED_BY, submittedData.get(ANSWERED_BY) instanceof String answeredBy ? answeredBy : "");

        for (Map<String, Object> input : answerableInputs) {
            String fieldName = getFieldName(input);

            outputData.put(fieldName, resolvedData.get(fieldName));
        }

        ResumeResponse resumeResponse = ResumeResponse.of(outputData);

        resumeResponse.clear();
        resumeResponse.putAll(outputData);

        return resumeResponse;
    }

    private static void checkInputs(List<Map<String, Object>> inputs) {
        for (Map<String, Object> input : inputs) {
            String fieldName = getFieldName(input);

            if (fieldName != null && RESERVED_FIELD_NAMES.contains(fieldName)) {
                throw new IllegalArgumentException(
                    "A form field may not be named 'answered', 'answeredBy', 'approved' or 'approvedBy'.");
            }
        }

        for (Map<String, Object> input : inputs) {
            FieldType fieldType = ApprovalFormOutputs.getFieldType(input);

            if (fieldType == null) {
                String fieldName = getFieldName(input);

                throw new IllegalArgumentException(
                    "The form field" + (fieldName == null ? "" : " '" + fieldName + "'") +
                        " has an unknown field type: " + input.get(FIELD_TYPE) + ".");
            }

            if (fieldType == FieldType.FILE_INPUT) {
                throw new IllegalArgumentException("A form cannot ask for a file.");
            }
        }
    }

    private static List<Map<String, Object>> toFormInputs(List<Map<String, Object>> inputs) {
        List<Map<String, Object>> formInputs = new ArrayList<>();

        for (Map<String, Object> input : inputs) {
            Map<String, Object> formInput = new HashMap<>(input);

            if (ApprovalFormOutputs.getFieldType(input) == FieldType.CUSTOM_HTML) {
                formInput.remove(FIELD_NAME);
            }

            formInputs.add(formInput);
        }

        if (getAnswerableInputs(formInputs).isEmpty()) {
            formInputs.add(
                Map.of(
                    FIELD_NAME, ANSWER, FIELD_LABEL, "Answer", FIELD_TYPE, FieldType.TEXTAREA.getValue(), REQUIRED,
                    true));
        }

        return formInputs;
    }

    private static List<Map<String, Object>> getAnswerableInputs(List<Map<String, Object>> inputs) {
        return inputs.stream()
            .filter(
                input -> getFieldName(input) != null &&
                    ApprovalFormOutputs.getFieldType(input) != FieldType.CUSTOM_HTML)
            .toList();
    }

    private static List<Map<String, Object>> getFormInputs(
        Parameters continueParameters, Parameters inputParameters) {

        Map<String, ?> continueParameterMap = continueParameters.toMap();

        if (continueParameterMap.get(MetadataConstants.APPROVAL_FORM_PARAMETERS) instanceof Map<?, ?> formParameters &&
            formParameters.get(INPUTS) instanceof Collection<?> inputCollection) {

            return toInputs(inputCollection);
        }

        return toFormInputs(getInputs(inputParameters));
    }

    private static List<Map<String, Object>> getInputs(Parameters inputParameters) {
        return toInputs(inputParameters.getList(INPUTS, List.of()));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> toInputs(Collection<?> inputCollection) {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (Object input : inputCollection) {
            if (input instanceof Map<?, ?> inputMap) {
                inputs.add((Map<String, Object>) inputMap);
            }
        }

        return inputs;
    }

    private static @Nullable String getFieldName(Map<String, Object> input) {
        String fieldName = ApprovalFormOutputs.getFieldName(input);

        return fieldName == null || fieldName.isBlank() ? null : fieldName;
    }

    private static String getFormTitle(Parameters inputParameters) {
        String title = inputParameters.getString(TITLE);

        return title == null || title.isBlank() ? DEFAULT_TITLE : title;
    }

    private static Instant getExpiresAt(Parameters inputParameters) {
        Integer waitFor = inputParameters.getInteger(WAIT_FOR);

        if (waitFor == null || waitFor < 1) {
            waitFor = 1;
        }

        ChronoUnit chronoUnit = switch (inputParameters.getString(WAIT_FOR_UNIT, DAYS)) {
            case MINUTES -> ChronoUnit.MINUTES;
            case HOURS -> ChronoUnit.HOURS;
            default -> ChronoUnit.DAYS;
        };

        return Instant.now()
            .plus(waitFor, chronoUnit);
    }

    private static List<ApprovalChannel> getApprovalChannels(
        Parameters extensions, Map<String, ComponentConnection> componentConnections) {

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        return clusterElementMap.getClusterElements(APPROVAL_CHANNELS)
            .stream()
            .map(clusterElement -> new ApprovalChannel(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName(), clusterElement.getParameters(),
                componentConnections.get(clusterElement.getWorkflowNodeName())))
            .toList();
    }
}
