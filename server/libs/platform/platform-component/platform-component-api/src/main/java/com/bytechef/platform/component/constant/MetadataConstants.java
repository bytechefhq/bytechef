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

package com.bytechef.platform.component.constant;

import com.bytechef.platform.component.definition.Respondents;

/**
 * @author Ivica Cardic
 */
public class MetadataConstants {

    public static final String APPROVAL_FORM_PARAMETERS = "approvalFormParameters";
    public static final String APPROVAL_RAISED_AT = "approvalRaisedAt";
    public static final String APPROVAL_RESUME = "__BYTECHEF_APPROVAL_RESUME__";
    public static final String APPROVAL_REVIEWER_REQUIRED = "approvalReviewerRequired";
    public static final String CALLABLE_RESPONSE = "__callableResponse";
    public static final String CANCELLED_JOB_RESUME_ID = "cancelledJobResumeId";

    public static final String CLAIMED_JOB_RESUME_ID = "__BYTECHEF_CLAIMED_JOB_RESUME_ID__";
    public static final String CONNECTION_IDS = "connectionIds";
    public static final String CONSUMED_APPROVAL_IDS = "consumedApprovalIds";
    public static final String CONSUMED_JOB_RESUME_ID = "consumedJobResumeId";
    public static final String WEBHOOK_DELIVERY_ID = "webhookDeliveryId";
    public static final String WEBHOOK_RESPONSE = "__webhookResponse";
    public static final String DELIVERED_CHANNELS = "deliveredChannels";
    public static final String EDITOR_ENVIRONMENT = "editorEnvironment";
    public static final String ENVIRONMENT_ID = "environmentId";
    public static final String EXPIRED_JOB_RESUME_ID = "expiredJobResumeId";
    public static final String JOB_PRINCIPAL_ID = "jobPrincipalId";
    public static final String JOB_PRINCIPAL_WORKFLOW_ID = "jobPrincipalWorkflowId";
    public static final String JOB_RESUME_ID = "jobResumeId";
    public static final String LAST_RESUMED_TASK_EXECUTION_ID = "lastResumedTaskExecutionId";
    public static final String PAUSABLE_TEST_RUN = "pausableTestRun";
    public static final String QUESTION_RESUME = "__BYTECHEF_QUESTION_RESUME__";
    public static final String QUEUED_SUSPENDS = "queuedSuspends";
    public static final String RESPONDENT_CONNECTION_IDS = Respondents.RESPONDENT_CONNECTION_IDS;
    public static final String RESPONDENTS = Respondents.RESPONDENTS;
    public static final String RESTARTED_BY = "restartedBy";
    public static final String RESUME_DATA = "__resumeData";
    public static final String STARTED_BY = "startedBy";
    public static final String STREAMING_RESUME = "__BYTECHEF_STREAMING_RESUME__";

    public static final String STREAMED_EXECUTION = "__BYTECHEF_STREAMED_EXECUTION__";
    public static final String SUBFLOW_BATCH = "__BYTECHEF_SUBFLOW_BATCH__";
    public static final String SUBFLOW_OUTCOMES = "__BYTECHEF_SUBFLOW_OUTCOMES__";
    public static final String SUBFLOW_RESUME = "__BYTECHEF_SUBFLOW_RESUME__";

    public static final String SUBFLOW_JOB = "__BYTECHEF_SUBFLOW_JOB__";
    public static final String SUSPEND = "suspend";
    public static final String SYNC_EXECUTION = "__BYTECHEF_SYNC_EXECUTION__";
    public static final String TASK_EXECUTION_RESUME_ID = "taskExecutionResumeId";
    public static final String TEST_RUN_ENVIRONMENT_ID = "testRunEnvironmentId";
    public static final String TEST_RUN_INTERACTION = "testRunInteraction";
    public static final String TEST_RUN_ROOT_JOB_ID = "testRunRootJobId";
    public static final String TEST_RUN_WORKFLOW_ID = "testRunWorkflowId";
    public static final String TYPE = "type";
    public static final String WORKFLOW_ID = "workflowId";
}
