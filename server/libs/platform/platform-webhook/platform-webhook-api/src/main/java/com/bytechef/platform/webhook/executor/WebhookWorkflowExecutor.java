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

package com.bytechef.platform.webhook.executor;

import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/**
 * Defines the contract for executing and managing webhook-based workflow executions. Provides methods to execute
 * workflows asynchronously, synchronously, or with SSE streaming support. Additionally, includes validation
 * capabilities for webhook requests during execution or enablement processes.
 *
 * @author Ivica Cardic
 */
public interface WebhookWorkflowExecutor {

    /**
     * The reason given when a resume answers {@link JobResumeOutcome#REVIEWER_REQUIRED}.
     */
    String REVIEWER_REQUIRED_MESSAGE =
        "This request needs an identified approver. It is still open: an administrator can approve it under " +
            "Approval Tasks in ByteChef.";

    /**
     * Executes a webhook workflow asynchronously based on the provided workflow execution identifier and webhook
     * request.
     *
     * @param workflowExecutionId the unique identifier of the workflow execution, providing details such as tenant,
     *                            type, and trigger
     * @param webhookRequest      the webhook request containing headers, parameters, and body relevant to the execution
     * @throws com.bytechef.exception.ConfigurationException if the trigger is an App Event trigger, which starts only
     *                                                       when its event is fired
     */
    void executeAsync(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest);

    /**
     * Executes a webhook workflow asynchronously based on the provided workflow execution identifier, webhook request,
     * and server-sent events (SSE) stream bridge.
     *
     * @param workflowExecutionId the unique identifier of the workflow execution, including tenant, type, workflow
     *                            UUID, and trigger details
     * @param webhookRequest      the webhook request containing headers, parameters, and body pertinent to the workflow
     *                            execution
     * @param sseStreamBridge     the server-sent events (SSE) stream bridge used to facilitate real-time event
     *                            handling, such as events, errors, and stream completion
     * @return a {@code CompletableFuture<Void>} that completes when the workflow run finishes, suspends, stops or fails
     * @throws com.bytechef.exception.ConfigurationException if the trigger is an App Event trigger, which starts only
     *                                                       when its event is fired
     */
    CompletableFuture<Void> executeAsync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, SseStreamBridge sseStreamBridge);

    /**
     * Executes a webhook workflow synchronously based on the provided workflow execution identifier and webhook
     * request. Used for the non-streaming chat reply path: the workflow runs to completion, the
     * {@code chat/responseToRequest} step's {@code WebhookResponse} is collected via the task-execution-complete
     * callback, and the final outputs map is returned. For streaming AI agent workflows, callers should route through
     * {@link #executeAsync(WorkflowExecutionId, WebhookRequest, SseStreamBridge)} instead so per-token deltas reach the
     * bridge as the AI agent produces them.
     *
     * @param workflowExecutionId the unique identifier of the workflow execution, including details such as tenant,
     *                            type, and trigger
     * @param webhookRequest      the webhook request containing headers, parameters, and body relevant to the execution
     * @return the result of the synchronous execution, or {@code null} if no result is returned
     * @throws com.bytechef.exception.ConfigurationException if the trigger is an App Event trigger, which starts only
     *                                                       when its event is fired
     */
    @Nullable
    Object executeSync(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest);

    /**
     * @throws com.bytechef.exception.ConfigurationException if the trigger is an App Event trigger, which starts only
     *                                                       when its event is fired
     */
    @Nullable
    Object executeSync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, LongConsumer jobIdListener);

    @Nullable
    Object executeSync(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata);

    long executeStreamed(
        String workflowId, long jobPrincipalId, PlatformType platformType, Map<String, ?> inputs,
        Map<String, ?> metadata, SseStreamBridge sseStreamBridge, LongConsumer jobCreatedCallback);

    void stopSyncJob(long jobId);

    /**
     * Executes a workflow with streaming output. Events are pushed to {@code sseStreamBridge} as the workflow runs;
     * completion, suspension and errors are signalled via {@link SseStreamBridge#onComplete()},
     * {@link SseStreamBridge#onSuspend()} and {@link SseStreamBridge#onError}. The bridge also receives
     * {@link SseStreamBridge#onComplete()} when the returned future completes, after a suspension or error has already
     * been signalled, so a bridge must act only on the first of these terminal calls.
     *
     * <p>
     * When the workflow is disabled, the bridge receives a synchronous {@link SseStreamBridge#onError} call with an
     * {@code IllegalStateException}. For an App Event trigger, which starts only when its event is fired, it receives
     * one with a {@code ConfigurationException}. In both cases the returned future is already completed.
     * </p>
     *
     * @param workflowExecutionId the workflow execution to invoke
     * @param webhookRequest      the request payload
     * @param sseStreamBridge     the transport-specific event sink (SSE emitter wrap, AG-UI bridge, etc.)
     * @return a future that completes when the workflow run finishes, suspends, stops or fails
     */
    CompletableFuture<Void> stream(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, SseStreamBridge sseStreamBridge);

    CompletableFuture<Void> stream(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata,
        SseStreamBridge sseStreamBridge);

    /**
     * Resumes a suspended job in this server and streams the resumed run's events to {@code sseStreamBridge}, as the
     * {@code /job/resume/{id}} endpoint does for a client that accepts {@code text/event-stream}, without going through
     * HTTP. While the job has not finished suspending yet the resume is retried, with a growing interval, for up to 10
     * seconds. A resume that loses a race with a concurrent one answers {@link JobResumeOutcome#GONE}. The bridge stays
     * registered until the resumed run finishes, suspends, stops or fails. An approval submitted without the form
     * inputs it requires throws {@code ApprovalInputException}.
     *
     * @param resumeId        the possibly signed resume id of the suspended job
     * @param data            the resume data, such as the approval decision or the answer to a question
     * @param sseStreamBridge the bridge that receives the resumed run's events
     * @return the outcome of the resume; only {@link JobResumeOutcome#OK} streams events to the bridge
     */
    JobResumeOutcome resumeStreaming(String resumeId, Map<String, Object> data, SseStreamBridge sseStreamBridge);

    JobResumeOutcome resumeStreaming(
        String resumeId, Map<String, Object> data, @Nullable Responder responder, SseStreamBridge sseStreamBridge);

    /**
     * Returns the trigger flags associated with the workflow's webhook trigger. Cached lookup — the underlying
     * {@code TriggerDefinitionService} call is the same one the controller already uses to decide between sync and
     * async dispatch on the HTTP path.
     */
    WebhookTriggerFlags getWebhookTriggerFlags(WorkflowExecutionId workflowExecutionId);

    WorkflowNodeType getTriggerType(WorkflowExecutionId workflowExecutionId);

    /**
     * Returns the trigger flags of a webhook trigger whose enabling is still in progress, so the workflow version that
     * contains it is not visible yet.
     *
     * @param workflowExecutionId the workflow execution id
     * @return the trigger flags, or an empty result when the trigger is not being enabled or is already live
     */
    Optional<WebhookTriggerFlags> fetchPendingWebhookTriggerFlags(WorkflowExecutionId workflowExecutionId);

    /**
     * Returns {@code true} when the workflow contains at least one task whose action streams output (e.g.
     * {@code openAi/v1/streamAsk}, {@code aiAgent/v1/streamChat}).
     */
    boolean hasStreamingTask(WorkflowExecutionId workflowExecutionId);

    /**
     * Checks whether the workflow contains a task that can pause the run: an approval, a wait or an approval gate.
     *
     * @param workflowExecutionId the workflow execution id
     * @return {@code true} when the workflow contains a suspending task
     */
    boolean hasSuspendingTask(WorkflowExecutionId workflowExecutionId);

    /**
     * Returns whether the workflow or the trigger named in the execution id is disabled.
     *
     * @param workflowExecutionId the workflow execution id
     * @return {@code true} when the workflow or its trigger is disabled
     */
    boolean isWorkflowDisabled(WorkflowExecutionId workflowExecutionId);

    /**
     * Returns the immediate response an asynchronous webhook trigger sends to the caller, built from the trigger
     * parameters evaluated against the workflow inputs. The incoming request is never used.
     *
     * @param workflowExecutionId the unique identifier for the workflow execution containing details such as tenant,
     *                            type, and trigger
     * @return the configured response, or {@code null} when the trigger uses the default response
     */
    @Nullable
    WebhookResponse getWebhookResponse(WorkflowExecutionId workflowExecutionId);

    /**
     * Validates the provided webhook request against the trigger of the given workflow execution without executing the
     * workflow.
     *
     * @param workflowExecutionId the unique identifier for the workflow execution containing details such as tenant,
     *                            type, and trigger
     * @param webhookRequest      the webhook request with headers, parameters, and body to validate
     * @return a {@link WebhookValidateResponse} instance encapsulating the status, headers, and body of the validation
     */
    WebhookValidateResponse validate(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest);

    /**
     * Validates the provided webhook request during the enablement process of a workflow execution.
     *
     * @param workflowExecutionId the unique identifier for the workflow execution, containing details such as tenant,
     *                            type, trigger, and workflow specifics
     * @param webhookRequest      the webhook request containing headers, parameters, and body relevant to the
     *                            enablement process
     * @return a {@link WebhookValidateResponse} containing the status, headers, and response body of the validation
     *         process
     */
    WebhookValidateResponse validateOnEnable(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest);

    /**
     * Validates the webhook request a provider sends while the trigger is being enabled.
     *
     * @param workflowExecutionId the workflow execution id
     * @param webhookRequest      the webhook request to validate
     * @return the validation response
     */
    WebhookValidateResponse validatePendingEnable(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest);
}
