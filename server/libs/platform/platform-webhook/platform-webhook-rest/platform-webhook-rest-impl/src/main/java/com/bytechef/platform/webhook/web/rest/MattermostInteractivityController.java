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

package com.bytechef.platform.webhook.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@ConditionalOnCoordinator
public class MattermostInteractivityController {

    private static final Logger log = LoggerFactory.getLogger(MattermostInteractivityController.class);

    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public MattermostInteractivityController(
        JobResumeFacade jobResumeFacade, JobService jobService,
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider) {

        this.jobResumeFacade = jobResumeFacade;
        this.approvalTokens = approvalTokensObjectProvider.getIfAvailable();
        this.approvalResolutionLookup = new ApprovalResolutionLookup(jobService, approvalTokens);
    }

    @SuppressFBWarnings(
        value = "SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING",
        justification = "CSRF does not apply: Mattermost posts here directly; the resume token in the context is the "
            + "capability, same as the hosted-form link")
    @PostMapping(value = "/mattermost/interactivity", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleInteractivity(@RequestBody Map<String, Object> payload) {
        Object contextObject = payload.get("context");

        if (!(contextObject instanceof Map<?, ?> context)) {
            return ResponseEntity.ok(update("This approval request is malformed."));
        }

        Object resumeIdObject = context.get("resumeId");

        if (!(resumeIdObject instanceof String resumeId)) {
            return ResponseEntity.ok(update("This approval request is malformed."));
        }

        boolean approved = Boolean.TRUE.equals(context.get("approved"));

        String tenantId = resolveTenantId(resumeId);

        if (tenantId == null) {
            return ResponseEntity.ok(update("This approval is no longer available."));
        }

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(tenantId, () -> jobResumeFacade.resumeJob(resumeId, Map.of("approved", approved)));
        } catch (ApprovalInputException approvalInputException) {
            return ResponseEntity.ok(Map.of("ephemeral_text", NOT_A_DECISION_TEXT));
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            return ResponseEntity.ok(Map.of("ephemeral_text", WAITING_FOR_ANOTHER_STEP_TEXT));
        }

        if (outcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            return ResponseEntity.ok(Map.of("ephemeral_text", JobResumeFacade.NOT_YET_SUSPENDED_TEXT));
        }

        if (outcome == JobResumeOutcome.REVIEWER_REQUIRED) {
            return ResponseEntity.ok(Map.of("ephemeral_text", REVIEWER_REQUIRED_TEXT));
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            return ResponseEntity.ok(Map.of("ephemeral_text", JobResumeFacade.NOT_ALLOWED_TEXT));
        }

        return ResponseEntity.ok(update(switch (outcome) {
            case OK -> approved ? ":white_check_mark: Approved." : ":no_entry_sign: Discarded.";
            case GONE -> switch (approvalResolutionLookup.describe(resumeId)) {
                case RESOLVED -> ":information_source: This approval was already resolved.";
                case EXPIRED -> ":hourglass: This approval expired before it was resolved.";
                case UNAVAILABLE -> ":warning: This approval is no longer available.";
            };
            case INVALID_ID, JOB_FAILED, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED ->
                ":warning: This approval is no longer available.";
        }));
    }

    private @Nullable String resolveTenantId(String resumeId) {
        String innerToken = approvalTokens == null
            ? resumeId
            : approvalTokens.resolveInnerToken(resumeId)
                .orElse(null);

        if (innerToken == null) {
            return null;
        }

        try {
            return JobResumeId.parse(innerToken)
                .getTenantId();
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug("Could not parse the Mattermost approval resume id: {}", exception.getMessage());
            }

            return null;
        }
    }

    private static JobResumeOutcome resumeInTenant(String tenantId, Callable<JobResumeOutcome> resume) {
        try {
            return TenantContext.callWithTenantId(tenantId, resume);
        } catch (RuntimeException runtimeException) {
            if (runtimeException.getCause() instanceof ApprovalInputException approvalInputException) {
                throw approvalInputException;
            }

            throw runtimeException;
        }
    }

    private static Map<String, Object> update(String message) {
        return Map.of("update", Map.of("message", message));
    }
}
