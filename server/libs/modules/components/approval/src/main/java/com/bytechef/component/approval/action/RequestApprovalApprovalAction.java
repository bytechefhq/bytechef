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

package com.bytechef.component.approval.action;

import static com.bytechef.component.approval.constant.ApprovalConstants.EXPIRES_IN;
import static com.bytechef.component.approval.constant.ApprovalConstants.EXPIRES_IN_UNIT;
import static com.bytechef.component.approval.constant.ApprovalConstants.EXPIRES_IN_UNIT_DAYS;
import static com.bytechef.component.approval.constant.ApprovalConstants.EXPIRES_IN_UNIT_HOURS;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Property.ControlType.TEXT_AREA;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FALLBACK;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.PUBLIC_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.platform.ai.approval.ApprovalChannelDescriptions;
import com.bytechef.platform.ai.tool.TestRunInteractions;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ApprovalFormInputs;
import com.bytechef.platform.component.definition.ApprovalFormOutputs;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class RequestApprovalApprovalAction {

    private static final Logger log = LoggerFactory.getLogger(RequestApprovalApprovalAction.class);

    private static final String APPROVED = "approved";
    private static final String APPROVED_BY = "approvedBy";
    private static final String COMMENT = "comment";
    private static final String FORM_URL = "formUrl";

    private final ClusterElementDefinitionService clusterElementDefinitionService;

    private RequestApprovalApprovalAction(ClusterElementDefinitionService clusterElementDefinitionService) {
        this.clusterElementDefinitionService = clusterElementDefinitionService;
    }

    public static ModifiableActionDefinition of(ClusterElementDefinitionService clusterElementDefinitionService) {
        RequestApprovalApprovalAction requestApprovalApprovalAction = new RequestApprovalApprovalAction(
            clusterElementDefinitionService);

        return action("requestApproval")
            .title("Request Approval")
            .description("Sends an approval request and waits for a human to approve or reject.")
            .properties(
                string(FORM_TITLE)
                    .label("Form Title")
                    .description("The title for the approval form. Displayed as the main heading.")
                    .required(false),
                string(FORM_DESCRIPTION)
                    .label("Form Description")
                    .description("A description shown under the form title. Use \\n or <br> for line breaks.")
                    .controlType(TEXT_AREA)
                    .required(false),
                ApprovalFormOutputs.inputsProperty(true),
                integer(EXPIRES_IN)
                    .label("Expires In")
                    .description(
                        "How long the approval request stays resolvable. When it lapses, the request can no longer " +
                            "be approved and the paused run is failed. Defaults to 60 days.")
                    .minValue(1)
                    .required(false),
                string(EXPIRES_IN_UNIT)
                    .label("Expires In Unit")
                    .description("The time unit for the Expires In value.")
                    .options(
                        option("Hours", EXPIRES_IN_UNIT_HOURS),
                        option("Days", EXPIRES_IN_UNIT_DAYS))
                    .defaultValue(EXPIRES_IN_UNIT_DAYS)
                    .required(false),
                Respondents.property())
            .output(RequestApprovalApprovalAction::output)
            .help("", "https://docs.bytechef.io/reference/components/approval_v1#request-approval")
            .perform((MultipleConnectionsPerformFunction) requestApprovalApprovalAction::perform)
            .resumePerform(RequestApprovalApprovalAction::resumePerform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    protected static OutputResponse output(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());
        List<ModifiableValueProperty<?, ?>> properties = new ArrayList<>();

        properties.add(bool(APPROVED));
        properties.add(string(COMMENT));
        properties.add(string(APPROVED_BY));

        properties.addAll(ApprovalFormOutputs.fieldProperties(inputs));

        return OutputResponse.of(object().properties(properties.toArray(new ModifiableValueProperty[0])));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(
        Parameters inputParameters, Map<String, ComponentConnection> componentConnections, Parameters extensions,
        ActionContext context) throws Exception {

        ActionContextAware actionContextAware = (ActionContextAware) context;

        List<ClusterElement> approvalChannels = getApprovalChannels(extensions);

        Optional<List<Respondent>> respondents = Respondents.read(inputParameters);

        respondents.ifPresent(
            respondentList -> Respondents.checkBeforeAsking(
                respondentList, approvalChannels.stream()
                    .map(ClusterElement::getComponentName)
                    .toList()));

        Instant expiresAt = getExpiresAt(inputParameters);

        if (actionContextAware.isPausableTestRun()) {
            suspendTestRun(inputParameters, extensions, expiresAt, actionContextAware);

            return null;
        }

        actionContextAware.checkRunControl();

        ApprovalLinks approvalLinks = actionContextAware.getApprovalLinks(expiresAt);

        if (approvalLinks == null) {
            throw new IllegalStateException(
                "Cannot generate approval form URL. Ensure the server's public URL is configured and the workflow is " +
                    "running in a proper execution context.");
        }

        String formUrl = approvalLinks.formUrl();

        Map<String, Object> additionalContinueParameters = new HashMap<>();

        if (!actionContextAware.isEditorEnvironment()) {
            List<String> deliveredComponentNames = deliverToChannels(
                approvalChannels, inputParameters, componentConnections, approvalLinks, expiresAt,
                respondents.orElse(null), actionContextAware);

            additionalContinueParameters.put(MetadataConstants.DELIVERED_CHANNELS, deliveredComponentNames);
        }

        respondents.ifPresent(
            respondentList -> additionalContinueParameters.putAll(
                Respondents.toContinueParameters(
                    respondentList, approvalChannels.stream()
                        .map(approvalChannel -> componentConnections.get(approvalChannel.getWorkflowNodeName()))
                        .toList())));

        suspend(context, formUrl, expiresAt, additionalContinueParameters);

        return null;
    }

    private void suspendTestRun(
        Parameters inputParameters, Parameters extensions, Instant expiresAt, ActionContextAware actionContextAware) {

        List<ApprovalChannel> approvalChannels = getApprovalChannels(extensions).stream()
            .map(clusterElement -> new ApprovalChannel(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName(), clusterElement.getParameters(), null))
            .toList();

        Map<String, Object> interaction = TestRunInteractions.approvalRequest(
            inputParameters.getString(FORM_TITLE), inputParameters.getString(FORM_DESCRIPTION), expiresAt,
            ApprovalChannelDescriptions.describeChannels(approvalChannels, clusterElementDefinitionService), null,
            null, inputParameters.getList(INPUTS, List.of()));

        Instant raisedAt = Instant.now();

        actionContextAware.suspend(
            new Suspend(
                Map.of(
                    MetadataConstants.APPROVAL_RAISED_AT, raisedAt.toString(),
                    MetadataConstants.TEST_RUN_INTERACTION, interaction),
                expiresAt));
    }

    private static List<ClusterElement> getApprovalChannels(Parameters extensions) {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        return clusterElementMap.getClusterElements(APPROVAL_CHANNELS);
    }

    private List<String> deliverToChannels(
        List<ClusterElement> approvalChannels, Parameters inputParameters,
        Map<String, ComponentConnection> componentConnections, ApprovalLinks approvalLinks, Instant expiresAt,
        @Nullable List<Respondent> respondents, ActionContextAware actionContextAware) {

        if (approvalChannels.isEmpty()) {
            throw new IllegalStateException("Add at least one channel to ask for approval through.");
        }

        List<String> deliveredComponentNames = new ArrayList<>();
        List<String> failureMessages = new ArrayList<>();
        List<Exception> failureExceptions = new ArrayList<>();

        List<ClusterElement> orderedApprovalChannels = approvalChannels.stream()
            .sorted(Comparator.comparing(RequestApprovalApprovalAction::isFallback))
            .toList();

        for (ClusterElement approvalChannel : orderedApprovalChannels) {
            if (isFallback(approvalChannel) && !deliveredComponentNames.isEmpty()) {
                continue;
            }

            ComponentConnection componentConnection = componentConnections.get(
                approvalChannel.getWorkflowNodeName());

            Map<String, Object> channelInputParameters = MapUtils.concat(
                new HashMap<>(inputParameters.toMap()), new HashMap<>(approvalChannel.getParameters()));

            Respondents.removeFrom(channelInputParameters);

            channelInputParameters.remove(REQUEST_KIND);
            channelInputParameters.putAll(Respondents.toRequestParameters(respondents));

            Respondents.removeEmailsUnlessNeeded(channelInputParameters, approvalChannel.getComponentName());

            channelInputParameters.put(EXPIRES_AT, expiresAt.toString());
            channelInputParameters.put(PUBLIC_URL, approvalLinks.publicUrl());
            channelInputParameters.put(RESUME_ID, approvalLinks.resumeId());
            channelInputParameters.put(RESUME_URL, approvalLinks.resumeUrl());

            if (approvalLinks.shortResumeId() == null) {
                channelInputParameters.remove(SHORT_RESUME_ID);
            } else {
                channelInputParameters.put(SHORT_RESUME_ID, approvalLinks.shortResumeId());
            }

            try {
                clusterElementDefinitionService.executeApprovalChannel(
                    approvalChannel.getComponentName(), approvalChannel.getComponentVersion(),
                    approvalChannel.getClusterElementName(), channelInputParameters, approvalLinks.formUrl(),
                    componentConnection, actionContextAware);

                deliveredComponentNames.add(approvalChannel.getComponentName());
            } catch (Exception exception) {
                failureMessages.add(
                    approvalChannel.getComponentName() + "/" + approvalChannel.getClusterElementName() + ": " +
                        getRootCauseMessage(exception));
                failureExceptions.add(exception);

                if (exception instanceof ComponentDisabledException) {
                    log.warn(
                        "Approval channel {}/{} was skipped: {}", approvalChannel.getComponentName(),
                        approvalChannel.getClusterElementName(), exception.getMessage());
                } else {
                    log.warn(
                        "Approval channel {}/{} failed to deliver the approval request",
                        approvalChannel.getComponentName(), approvalChannel.getClusterElementName(), exception);
                }
            }
        }

        if (!Respondents.canAnswerAfterDelivery(respondents, deliveredComponentNames)) {
            String message = deliveredComponentNames.isEmpty()
                ? "None of the " + approvalChannels.size() + " configured approval channels could deliver the " +
                    "approval request."
                : Respondents.NOBODY_REACHED_TEXT;

            IllegalStateException illegalStateException = new IllegalStateException(
                message + " " + String.join("; ", failureMessages));

            failureExceptions.forEach(illegalStateException::addSuppressed);

            throw illegalStateException;
        }

        return deliveredComponentNames;
    }

    private static boolean isFallback(ClusterElement approvalChannel) {
        return MapUtils.getBoolean(approvalChannel.getParameters(), FALLBACK, false);
    }

    private static String getRootCauseMessage(Throwable throwable) {
        Throwable rootCause = throwable;

        while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
            rootCause = rootCause.getCause();
        }

        String message = rootCause.getMessage();

        if (message == null || message.isBlank()) {
            message = throwable.getMessage();
        }

        if (message == null || message.isBlank()) {
            Class<?> rootCauseClass = rootCause.getClass();

            return rootCauseClass.getSimpleName();
        }

        return message;
    }

    private static void suspend(
        ActionContext context, String formUrl, Instant expiresAt, Map<String, Object> additionalContinueParameters) {

        Instant raisedAt = Instant.now();

        Map<String, Object> continueParameters = new HashMap<>(additionalContinueParameters);

        continueParameters.put(FORM_URL, formUrl);
        continueParameters.put(MetadataConstants.APPROVAL_RAISED_AT, raisedAt.toString());
        continueParameters.put(MetadataConstants.APPROVAL_RESUME, true);

        context.suspend(new Suspend(continueParameters, expiresAt));
    }

    private static Instant getExpiresAt(Parameters inputParameters) {
        Integer expiresIn = inputParameters.getInteger(EXPIRES_IN);

        if (expiresIn == null || expiresIn < 1) {
            return Instant.now()
                .plus(ActionContextAware.DEFAULT_APPROVAL_EXPIRY);
        }

        String expiresInUnit = inputParameters.getString(EXPIRES_IN_UNIT, EXPIRES_IN_UNIT_DAYS);

        ChronoUnit chronoUnit = EXPIRES_IN_UNIT_HOURS.equals(expiresInUnit) ? ChronoUnit.HOURS : ChronoUnit.DAYS;

        return Instant.now()
            .plus(expiresIn, chronoUnit);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static ResumeResponse resumePerform(
        Parameters inputParameters, Parameters connectionParameters, Parameters continueParameters, Parameters data,
        ActionContext context) {

        Map<String, Object> submittedData = new HashMap<>(data.toMap());

        ApprovalFormInputs.Resolution resolution = ApprovalFormInputs.resolve(
            inputParameters.getList(INPUTS, List.of()), submittedData,
            Boolean.TRUE.equals(submittedData.get(APPROVED)));

        Map<String, Object> dataMap = resolution.data();

        if (dataMap.get(COMMENT) == null) {
            dataMap.put(COMMENT, "");
        }

        if (dataMap.get(APPROVED_BY) == null) {
            dataMap.put(APPROVED_BY, "");
        }

        ResumeResponse response = ResumeResponse.of(dataMap);

        response.clear();
        response.putAll(dataMap);

        return response;
    }
}
