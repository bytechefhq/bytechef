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
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESPONDENTS_RESTRICTED;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;

import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.platform.component.definition.Respondents;
import java.util.List;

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

    static Object perform(Parameters inputParameters, ApprovalTaskFacade approvalTaskFacade) {
        ApprovalTask approvalTask = ApprovalTask.ofRequest(
            inputParameters.getString("formTitle"), inputParameters.getString("formDescription"),
            inputParameters.getRequiredString(RESUME_ID), inputParameters.getString(EXPIRES_AT));

        if (!askListedPeople(inputParameters, approvalTask, approvalTaskFacade)) {
            approvalTaskFacade.createApprovalTask(approvalTask);
        }

        return null;
    }

    private static boolean askListedPeople(
        Parameters inputParameters, ApprovalTask approvalTask, ApprovalTaskFacade approvalTaskFacade) {

        List<String> emails = inputParameters.getList(Respondents.RESPONDENT_EMAILS, String.class, List.of());

        if (!inputParameters.getBoolean(RESPONDENTS_RESTRICTED, false) || emails.isEmpty() ||
            ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND))) {

            return false;
        }

        RespondentApprovalTasks respondentApprovalTasks = approvalTaskFacade.createRespondentApprovalTasks(
            approvalTask, emails, false);

        return respondentApprovalTasks == RespondentApprovalTasks.CREATED;
    }
}
