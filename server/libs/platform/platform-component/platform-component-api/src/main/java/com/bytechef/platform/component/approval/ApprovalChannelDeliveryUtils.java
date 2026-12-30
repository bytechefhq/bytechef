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

package com.bytechef.platform.component.approval;

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.PUBLIC_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;

import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class ApprovalChannelDeliveryUtils {

    private static final Logger log = LoggerFactory.getLogger(ApprovalChannelDeliveryUtils.class);

    private ApprovalChannelDeliveryUtils() {
    }

    public static Map<String, Object> toRequestParameters(
        String formTitle, String formDescription, Instant expiresAt, ApprovalLinks approvalLinks) {

        Map<String, Object> requestParameters = new HashMap<>();

        requestParameters.put(FORM_TITLE, formTitle);
        requestParameters.put(FORM_DESCRIPTION, formDescription);
        requestParameters.put(EXPIRES_AT, expiresAt.toString());
        requestParameters.put(PUBLIC_URL, approvalLinks.publicUrl());
        requestParameters.put(RESUME_ID, approvalLinks.resumeId());
        requestParameters.put(RESUME_URL, approvalLinks.resumeUrl());

        if (approvalLinks.shortResumeId() != null) {
            requestParameters.put(SHORT_RESUME_ID, approvalLinks.shortResumeId());
        }

        return requestParameters;
    }

    public static @Nullable DeliveryReceipt deliver(
        ApprovalChannel channel, Map<String, Object> requestParameters, String formUrl,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext) {

        Map<String, Object> inputParameters = new HashMap<>(channel.parameters());

        Respondents.removeFrom(inputParameters);

        inputParameters.remove(REQUEST_KIND);
        inputParameters.remove(SHORT_RESUME_ID);
        inputParameters.putAll(requestParameters);

        Respondents.removeEmailsUnlessNeeded(inputParameters, channel.componentName());

        Object result = clusterElementDefinitionService.executeApprovalChannel(
            channel.componentName(), channel.componentVersion(), channel.clusterElementName(), inputParameters,
            formUrl, channel.componentConnection(), actionContext);

        return result instanceof DeliveryReceipt deliveryReceipt ? deliveryReceipt : null;
    }

    public static DeliveryResult deliverAll(
        List<ApprovalChannel> channels, Map<String, Object> requestParameters, String formUrl, int deliveredCount,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext) {

        List<DeliveredChannel> deliveredChannels = new ArrayList<>();
        List<String> disabledMessages = new ArrayList<>();
        Exception lastException = null;

        List<ApprovalChannel> orderedChannels = channels.stream()
            .sorted(Comparator.comparing(ApprovalChannel::fallback))
            .toList();

        for (ApprovalChannel channel : orderedChannels) {
            if (channel.fallback() && deliveredCount > 0) {
                continue;
            }

            try {
                DeliveryReceipt deliveryReceipt = deliver(
                    channel, requestParameters, formUrl, clusterElementDefinitionService, actionContext);

                deliveredChannels.add(new DeliveredChannel(channel, deliveryReceipt));
                deliveredCount++;
            } catch (ComponentDisabledException componentDisabledException) {
                lastException = componentDisabledException;

                disabledMessages.add(componentDisabledException.getMessage());

                log.warn(
                    "Approval channel {}/{} was skipped: {}", channel.componentName(), channel.clusterElementName(),
                    componentDisabledException.getMessage());
            } catch (Exception exception) {
                lastException = exception;

                log.warn(
                    "Approval channel {}/{} failed to deliver the request", channel.componentName(),
                    channel.clusterElementName(), exception);
            }
        }

        return new DeliveryResult(deliveredCount, deliveredChannels, disabledMessages, lastException);
    }

    public record DeliveredChannel(ApprovalChannel approvalChannel, @Nullable DeliveryReceipt deliveryReceipt) {
    }

    @SuppressFBWarnings("EI")
    public record DeliveryResult(
        int deliveredCount, List<DeliveredChannel> deliveredChannels, List<String> disabledMessages,
        @Nullable Exception lastException) {

        public List<String> deliveredComponentNames() {
            return deliveredChannels.stream()
                .map(DeliveredChannel::approvalChannel)
                .map(ApprovalChannel::componentName)
                .toList();
        }

        public String describeFailure(String message) {
            return Stream.concat(Stream.of(message), disabledMessages.stream())
                .distinct()
                .collect(Collectors.joining(" "));
        }
    }
}
