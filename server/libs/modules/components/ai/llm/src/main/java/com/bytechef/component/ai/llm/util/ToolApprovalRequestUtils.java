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

package com.bytechef.component.ai.llm.util;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.approval.ApprovalChannelDescriptions;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.tool.GatedToolSuspension.ApprovalRequest;
import com.bytechef.platform.ai.tool.TestRunInteractions;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveryResult;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ToolApprovalRequestUtils {

    public static final String EDITOR_ENVIRONMENT_RESULT =
        "The tool '%s' needs human approval, and approval requests cannot be sent in this test run, so the tool " +
            "was not run. Do not perform the action; tell the user that it needs approval, which is possible after " +
            "the workflow or agent is deployed.";

    private static final String CHAT_APPROVAL_CHANNEL_COMPONENT = "chat";
    private static final String CHAT_APPROVAL_CHANNEL_NAME = "chat";

    private ToolApprovalRequestUtils() {
    }

    @SuppressFBWarnings("EI")
    public record Request(
        String toolName, String toolInput, String formTitle, String formDescription, Instant expiresAt,
        @Nullable ApprovalChannel requiredApprovalChannel, List<ApprovalChannel> approvalChannels,
        Map<String, Object> additionalContinueParameters,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext) {
    }

    public static String describeToolCall(
        String toolName, String toolInput, ClusterElement clusterElement,
        ClusterElementDefinitionService clusterElementDefinitionService) {

        String description =
            "The AI agent wants to call the tool '" + toolName + "' with these arguments:\n\n" + toolInput;

        String fixedInputs = ToolInputDescriptionUtils.describeFixedInputs(
            clusterElement,
            clusterElementDefinitionService.getClusterElementDefinition(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName()));

        if (fixedInputs == null) {
            return description;
        }

        return description + "\n\nThese inputs are already set:\n\n" + fixedInputs;
    }

    public static String raise(Request request) {
        ActionContextAware actionContext = request.actionContext();

        boolean pausesTestRun = actionContext.isPausableTestRun() && request.requiredApprovalChannel() == null;

        if (actionContext.isEditorEnvironment() && !pausesTestRun) {
            return EDITOR_ENVIRONMENT_RESULT.formatted(request.toolName());
        }

        if (ToolSuspension.isSubflowBatch(actionContext.getSuspend())) {
            return ToolSuspension.deferredToolResult();
        }

        List<Respondent> respondents = getCheckedRespondents(request);

        if (actionContext.isEditorEnvironment()) {
            return suspendTestRun(request);
        }

        Instant now = Instant.now();

        ApprovalLinks approvalLinks = actionContext.getApprovalLinks(request.expiresAt());

        if (approvalLinks == null) {
            throw new ToolSuspensionException(
                "Cannot raise an approval request for tool '" + request.toolName() + "'. Ensure the server's public " +
                    "URL is configured and the workflow is running in a proper execution context.",
                new IllegalStateException("No resume URL is available"));
        }

        List<String> deliveredComponentNames;

        try {
            deliveredComponentNames = deliverApprovalRequest(request, respondents, approvalLinks);
        } catch (RuntimeException exception) {
            throw new ToolSuspensionException(
                "The approval request for tool '" + request.toolName() + "' could not be sent: " +
                    exception.getMessage(),
                exception);
        }

        GatedToolSuspension gatedToolSuspension = new GatedToolSuspension(
            request.toolName(), request.toolInput(),
            new ApprovalRequest(request.formTitle(), request.formDescription(), approvalLinks.formUrl(), now));

        Map<String, Object> continueParameters = gatedToolSuspension.toContinueParameters();

        continueParameters.put(MetadataConstants.DELIVERED_CHANNELS, deliveredComponentNames);

        return suspend(request, continueParameters);
    }

    private static String suspendTestRun(Request request) {
        GatedToolSuspension gatedToolSuspension = new GatedToolSuspension(request.toolName(), request.toolInput());

        Map<String, Object> continueParameters = gatedToolSuspension.toContinueParameters();

        List<Map<String, String>> channels = ApprovalChannelDescriptions.describeChannels(
            request.approvalChannels(), request.clusterElementDefinitionService());

        continueParameters.put(
            MetadataConstants.TEST_RUN_INTERACTION,
            TestRunInteractions.approvalRequest(
                request.formTitle(), request.formDescription(), request.expiresAt(), channels, request.toolName(),
                request.toolInput(), List.of()));

        return suspend(request, continueParameters);
    }

    private static String suspend(Request request, Map<String, Object> suspensionContinueParameters) {
        ActionContextAware actionContext = request.actionContext();

        Map<String, Object> continueParameters = new HashMap<>(request.additionalContinueParameters());

        continueParameters.putAll(suspensionContinueParameters);

        actionContext.suspend(new ActionContext.Suspend(continueParameters, request.expiresAt()));

        return ToolSuspension.suspendedToolResult(actionContext);
    }

    private static @Nullable List<Respondent> getCheckedRespondents(Request request) {
        List<Respondent> respondents = Respondents.fromContinueParameters(request.additionalContinueParameters())
            .orElse(null);

        if (respondents == null) {
            return null;
        }

        try {
            Respondents.checkBeforeAsking(respondents, getChannelComponentNames(request));

            return respondents;
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ToolSuspensionException(illegalArgumentException.getMessage(), illegalArgumentException);
        }
    }

    private static List<String> getChannelComponentNames(Request request) {
        List<String> channelComponentNames = new ArrayList<>();

        ApprovalChannel requiredApprovalChannel = request.requiredApprovalChannel();

        if (requiredApprovalChannel != null) {
            channelComponentNames.add(requiredApprovalChannel.componentName());
        }

        for (ApprovalChannel approvalChannel : request.approvalChannels()) {
            channelComponentNames.add(approvalChannel.componentName());
        }

        return channelComponentNames;
    }

    private static List<String> deliverApprovalRequest(
        Request request, @Nullable List<Respondent> respondents, ApprovalLinks approvalLinks) {

        ActionContextAware actionContext = request.actionContext();
        ApprovalChannel requiredApprovalChannel = request.requiredApprovalChannel();
        List<ApprovalChannel> approvalChannels = request.approvalChannels();
        ClusterElementDefinitionService clusterElementDefinitionService = request.clusterElementDefinitionService();
        String formUrl = approvalLinks.formUrl();

        Map<String, Object> requestParameters = ApprovalChannelDeliveryUtils.toRequestParameters(
            request.formTitle(), request.formDescription(), request.expiresAt(), approvalLinks);

        requestParameters.putAll(Respondents.toRequestParameters(respondents));

        List<String> deliveredComponentNames = new ArrayList<>();

        if (requiredApprovalChannel != null) {
            ApprovalChannelDeliveryUtils.deliver(
                requiredApprovalChannel, requestParameters, formUrl, clusterElementDefinitionService, actionContext);

            deliveredComponentNames.add(requiredApprovalChannel.componentName());
        } else if (approvalChannels.isEmpty()) {
            clusterElementDefinitionService.executeApprovalChannel(
                CHAT_APPROVAL_CHANNEL_COMPONENT, 1, CHAT_APPROVAL_CHANNEL_NAME, requestParameters, formUrl, null,
                actionContext);

            return List.of(CHAT_APPROVAL_CHANNEL_COMPONENT);
        }

        DeliveryResult deliveryResult = ApprovalChannelDeliveryUtils.deliverAll(
            approvalChannels, requestParameters, formUrl, requiredApprovalChannel == null ? 0 : 1,
            clusterElementDefinitionService, actionContext);

        deliveredComponentNames.addAll(deliveryResult.deliveredComponentNames());

        if (!Respondents.canAnswerAfterDelivery(respondents, deliveredComponentNames)) {
            String message = deliveredComponentNames.isEmpty()
                ? "None of the " + approvalChannels.size() + " configured approval channels could " +
                    "deliver the approval request for tool '" + request.toolName() + "'."
                : Respondents.NOBODY_REACHED_TEXT;

            throw new IllegalStateException(
                deliveryResult.describeFailure(message), deliveryResult.lastException());
        }

        return deliveredComponentNames;
    }
}
