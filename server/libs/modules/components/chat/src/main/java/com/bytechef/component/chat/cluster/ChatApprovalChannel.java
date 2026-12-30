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

package com.bytechef.component.chat.cluster;

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.ai.approval.ApprovalRequestEvents;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.util.StreamJobUtils;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class ChatApprovalChannel {

    private static final Logger log = LoggerFactory.getLogger(ChatApprovalChannel.class);

    private ChatApprovalChannel() {
    }

    public static ClusterElementDefinition<ApprovalChannelFunction> of(
        ApprovalTaskFacade approvalTaskFacade, JobService jobService, MessageBroker messageBroker) {

        return ComponentDsl.<ApprovalChannelFunction>clusterElement("chat")
            .title("Chat")
            .description(
                "Delivers the approval request as an inline card in the chat conversation that started the workflow " +
                    "run. Pair with a fallback channel for runs not started from chat.")
            .type(APPROVAL_CHANNELS)
            .object(
                () -> (inputParameters, connectionParameters, formUrl, context) -> perform(
                    inputParameters, formUrl, context, approvalTaskFacade, jobService, messageBroker));
    }

    static Object perform(
        Parameters inputParameters, String formUrl, ClusterElementContext context,
        ApprovalTaskFacade approvalTaskFacade, JobService jobService, MessageBroker messageBroker) {

        Long jobId = ((ClusterElementContextAware) context).getJobId();

        Job job = jobId == null ? null : jobService.getJob(jobId);

        Optional<Long> streamJobIdOptional = job == null
            ? Optional.empty() : StreamJobUtils.fetchStreamJobId(jobId, job.getMetadata());

        if (streamJobIdOptional.isEmpty()) {
            throw new IllegalStateException(
                "The chat approval channel requires a run with a chat origin, but this run was not started from a " +
                    "chat conversation. Configure a fallback approval channel for runs that are not started from " +
                    "chat.");
        }

        Map<String, Object> eventData = ApprovalRequestEvents.buildApprovalRequestEventData(inputParameters, formUrl);

        if (isApprovalWithAList(inputParameters)) {
            RespondentApprovalTasks respondentApprovalTasks = askOthers(
                inputParameters, jobId, job, approvalTaskFacade);

            if (respondentApprovalTasks != RespondentApprovalTasks.NOT_NEEDED && isStartedByAKnownPerson(job)) {
                eventData.put(
                    ApprovalRequestEvents.RESPONDENTS_ASKED,
                    respondentApprovalTasks == RespondentApprovalTasks.CREATED);

                if (respondentApprovalTasks == RespondentApprovalTasks.NO_ACCOUNT) {
                    eventData.remove("formUrl");
                }
            }
        }

        SseStreamEvent sseStreamEvent = new SseStreamEvent(
            streamJobIdOptional.get(), SseStreamEvent.EVENT_TYPE_DATA, eventData);

        sseStreamEvent.putMetadata(TenantContext.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

        messageBroker.send(SseStreamMessageRoute.SSE_STREAM_EVENTS, sseStreamEvent);

        return null;
    }

    private static RespondentApprovalTasks askOthers(
        Parameters inputParameters, long jobId, Job job, ApprovalTaskFacade approvalTaskFacade) {

        List<String> emails = inputParameters.getList(Respondents.RESPONDENT_EMAILS, String.class, List.of());

        if (emails.isEmpty()) {
            return RespondentApprovalTasks.NO_ACCOUNT;
        }

        ApprovalTask approvalTask = ApprovalTask.ofRequest(
            inputParameters.getString("formTitle"), inputParameters.getString("formDescription"),
            inputParameters.getRequiredString(ApprovalChannelFunction.RESUME_ID),
            inputParameters.getString(ApprovalChannelFunction.EXPIRES_AT));

        try {
            return approvalTaskFacade.createRespondentApprovalTasks(approvalTask, emails, true);
        } catch (RuntimeException runtimeException) {
            if (isStartedByAKnownPerson(job) && !isStartedByOneOf(job, emails) &&
                !isListed(approvalTask.getJobResumeId(), jobId, emails, approvalTaskFacade)) {

                throw runtimeException;
            }

            log.warn(
                "Could not create the approval tasks of the people who can answer run {}", jobId, runtimeException);

            return RespondentApprovalTasks.NOT_NEEDED;
        }
    }

    private static boolean isApprovalWithAList(Parameters inputParameters) {
        return inputParameters.getBoolean(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, false) &&
            !ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(ApprovalChannelFunction.REQUEST_KIND));
    }

    private static boolean isListed(
        String jobResumeId, long jobId, List<String> emails, ApprovalTaskFacade approvalTaskFacade) {

        try {
            RespondentApprovalTasks respondentApprovalTasks = approvalTaskFacade.fetchRespondentApprovalTasks(
                jobResumeId, emails);

            return respondentApprovalTasks == RespondentApprovalTasks.NOT_NEEDED;
        } catch (RuntimeException runtimeException) {
            log.warn("Could not check whether the person who started run {} can answer", jobId, runtimeException);

            return false;
        }
    }

    private static boolean isStartedByAKnownPerson(Job job) {
        return job.getMetadata(MetadataConstants.STARTED_BY) != null &&
            job.getMetadata(MetadataConstants.RESTARTED_BY) == null;
    }

    private static boolean isStartedByOneOf(Job job, List<String> emails) {
        String startedBy = String.valueOf(job.getMetadata(MetadataConstants.STARTED_BY));

        return emails.stream()
            .anyMatch(startedBy::equalsIgnoreCase);
    }
}
