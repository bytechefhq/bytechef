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

package com.bytechef.component.approval.task.cluster;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FALLBACK;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;

import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * @author Ivica Cardic
 */
public class ApprovalTaskApprovalChannel {

    public static ClusterElementDefinition<ApprovalChannelFunction> of(ApprovalTaskFacade approvalTaskFacade) {
        return ComponentDsl.<ApprovalChannelFunction>clusterElement("approvalTask")
            .title("Approval Task")
            .description("Sends an approval request via the Approval Task channel.")
            .type(APPROVAL_CHANNELS)
            .properties(
                bool(FALLBACK)
                    .label("Only as Fallback")
                    .description("Create an approval task only when no other channel could deliver the request.")
                    .defaultValue(false))
            .object(
                () -> (inputParameters, connectionParameters, formUrl, context) -> perform(
                    inputParameters, approvalTaskFacade));
    }

    private static Object perform(Parameters inputParameters, ApprovalTaskFacade approvalTaskFacade) {
        ApprovalTask approvalTask = ApprovalTask.builder()
            .name(inputParameters.getString("formTitle", "ApprovalTask"))
            .description(inputParameters.getString("formDescription"))
            .jobResumeId(inputParameters.getRequiredString(RESUME_ID))
            .status(ApprovalTask.Status.OPEN)
            .priority(ApprovalTask.Priority.MEDIUM)
            .dueDate(parseExpiresAt(inputParameters))
            .build();

        approvalTaskFacade.createApprovalTask(approvalTask);

        return null;
    }

    private static Instant parseExpiresAt(Parameters inputParameters) {
        String expiresAt = inputParameters.getString(EXPIRES_AT);

        if (expiresAt == null || expiresAt.isBlank()) {
            return null;
        }

        try {
            return Instant.parse(expiresAt);
        } catch (DateTimeParseException dateTimeParseException) {
            return null;
        }
    }
}
