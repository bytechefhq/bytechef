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

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.PUBLIC_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.approval.ApprovalChannelDescriptions;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.tool.GatedToolSuspension.ApprovalRequest;
import com.bytechef.platform.ai.tool.TestRunInteractions;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class ToolApprovalRequestUtils {

    public static final String EDITOR_ENVIRONMENT_RESULT =
        "The tool '%s' needs human approval, and approval requests cannot be sent in a workflow editor test run, so " +
            "the tool was not run. Do not perform the action; tell the user that it needs approval, which is only " +
            "possible when the workflow runs outside the editor.";

    private static final String CHAT_APPROVAL_CHANNEL_COMPONENT = "chat";
    private static final String CHAT_APPROVAL_CHANNEL_NAME = "chat";

    private static final Logger log = LoggerFactory.getLogger(ToolApprovalRequestUtils.class);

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

        try {
            deliverApprovalRequest(request, approvalLinks);
        } catch (RuntimeException exception) {
            throw new ToolSuspensionException(
                "The approval request for tool '" + request.toolName() + "' could not be sent: " +
                    exception.getMessage(),
                exception);
        }

        GatedToolSuspension gatedToolSuspension = new GatedToolSuspension(
            request.toolName(), request.toolInput(),
            new ApprovalRequest(request.formTitle(), request.formDescription(), approvalLinks.formUrl(), now));

        return suspend(request, gatedToolSuspension.toContinueParameters());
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

    private static void deliverApprovalRequest(Request request, ApprovalLinks approvalLinks) {
        ActionContextAware actionContext = request.actionContext();
        ApprovalChannel requiredApprovalChannel = request.requiredApprovalChannel();
        List<ApprovalChannel> approvalChannels = request.approvalChannels();
        ClusterElementDefinitionService clusterElementDefinitionService = request.clusterElementDefinitionService();
        String formUrl = approvalLinks.formUrl();

        Map<String, Object> serverOwnedParameters = new HashMap<>();

        serverOwnedParameters.put(FORM_TITLE, request.formTitle());
        serverOwnedParameters.put(FORM_DESCRIPTION, request.formDescription());
        serverOwnedParameters.put(EXPIRES_AT, request.expiresAt()
            .toString());
        serverOwnedParameters.put(PUBLIC_URL, approvalLinks.publicUrl());
        serverOwnedParameters.put(RESUME_ID, approvalLinks.resumeId());
        serverOwnedParameters.put(RESUME_URL, approvalLinks.resumeUrl());

        if (approvalLinks.shortResumeId() != null) {
            serverOwnedParameters.put(SHORT_RESUME_ID, approvalLinks.shortResumeId());
        }

        if (requiredApprovalChannel != null) {
            executeApprovalChannel(request, requiredApprovalChannel, serverOwnedParameters, formUrl);
        } else if (approvalChannels.isEmpty()) {
            clusterElementDefinitionService.executeApprovalChannel(
                CHAT_APPROVAL_CHANNEL_COMPONENT, 1, CHAT_APPROVAL_CHANNEL_NAME, serverOwnedParameters, formUrl,
                null, actionContext);

            return;
        }

        int deliveredCount = requiredApprovalChannel == null ? 0 : 1;
        Exception lastException = null;

        List<ApprovalChannel> orderedApprovalChannels = approvalChannels.stream()
            .sorted(Comparator.comparing(ApprovalChannel::fallback))
            .toList();

        for (ApprovalChannel approvalChannel : orderedApprovalChannels) {
            if (approvalChannel.fallback() && deliveredCount > 0) {
                continue;
            }

            try {
                executeApprovalChannel(request, approvalChannel, serverOwnedParameters, formUrl);

                deliveredCount++;
            } catch (Exception exception) {
                lastException = exception;

                log.warn(
                    "Approval channel {}/{} failed to deliver the tool approval request",
                    approvalChannel.componentName(), approvalChannel.clusterElementName(), exception);
            }
        }

        if (deliveredCount == 0) {
            throw new IllegalStateException(
                "None of the " + approvalChannels.size() + " configured approval channels could " +
                    "deliver the approval request for tool '" + request.toolName() + "'.",
                lastException);
        }
    }

    private static void executeApprovalChannel(
        Request request, ApprovalChannel approvalChannel, Map<String, Object> serverOwnedParameters, String formUrl) {

        Map<String, Object> inputParameters = new HashMap<>(approvalChannel.parameters());

        inputParameters.remove(SHORT_RESUME_ID);
        inputParameters.putAll(serverOwnedParameters);

        ClusterElementDefinitionService clusterElementDefinitionService = request.clusterElementDefinitionService();

        clusterElementDefinitionService.executeApprovalChannel(
            approvalChannel.componentName(), approvalChannel.componentVersion(), approvalChannel.clusterElementName(),
            inputParameters, formUrl, approvalChannel.componentConnection(), request.actionContext());
    }
}
