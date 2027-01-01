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

package com.bytechef.platform.webhook.web.rest.handler;

import com.bytechef.component.definition.approval.QuestionButtonPayload;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppPayloadUtils.Message;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class WhatsAppInteractivityHandler {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppInteractivityHandler.class);

    private static final List<String> REPLY_TYPES = List.of("button_reply", "list_reply");

    private static final String ALREADY_RESOLVED_TEXT = "ℹ️ This approval was already resolved.";
    private static final String EXPIRED_TEXT = "⌛ This approval expired before it was resolved.";
    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String NO_LONGER_AVAILABLE_TEXT = "⚠️ This approval is no longer available.";
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private static final String QUESTION_CLOSED_TEXT = "This question was already answered or has expired.";
    private static final String QUESTION_JOB_FAILED_TEXT =
        "The run ended, so this question can no longer be answered.";
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final VerifiedConnection UNAVAILABLE = VerifiedConnection.unverified();

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final ConnectionService connectionService;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;
    private final WhatsAppGraphClient whatsAppGraphClient;

    @SuppressFBWarnings("EI")
    public WhatsAppInteractivityHandler(
        ApprovalResolutionLookup approvalResolutionLookup, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, @Nullable ApprovalTokens approvalTokens, RestClient restClient) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.connectionService = connectionService;
        this.jobResumeFacade = jobResumeFacade;
        this.approvalTokens = approvalTokens;
        this.whatsAppGraphClient = new WhatsAppGraphClient(restClient);
    }

    public enum Result {
        HANDLED(200, true), HANDLED_PARTIALLY(200, false), IGNORED(200, false), UNAUTHORIZED(401, true),
        UNAVAILABLE(503, true);

        private final boolean last;
        private final int status;

        Result(int status, boolean last) {
            this.last = last;
            this.status = status;
        }

        public int getStatus() {
            return status;
        }

        public boolean isFinal() {
            return last;
        }
    }

    public Result handle(String rawBody, @Nullable String signature) {
        if (REPLY_TYPES.stream()
            .noneMatch(rawBody::contains)) {

            return Result.IGNORED;
        }

        List<RequestReply> requestReplies = new ArrayList<>();
        boolean otherMessages = false;

        for (Message message : WhatsAppPayloadUtils.getMessages(rawBody)) {
            RequestReply requestReply = toRequestReply(message);

            if (requestReply == null) {
                otherMessages = true;

                answerUnusablePick(message, rawBody, signature);
            } else {
                requestReplies.add(requestReply);
            }
        }

        if (requestReplies.isEmpty()) {
            return Result.IGNORED;
        }

        Map<Receiver, VerifiedConnection> verifiedConnections = new HashMap<>();

        for (RequestReply requestReply : requestReplies) {
            Receiver receiver = requestReply.receiver();

            if (verifiedConnections.containsKey(receiver)) {
                continue;
            }

            VerifiedConnection verifiedConnection =
                signature == null ? null : findVerifiedConnection(receiver, rawBody, signature);

            if (verifiedConnection == UNAVAILABLE) {
                return Result.UNAVAILABLE;
            }

            if (verifiedConnection == null) {
                log.warn("Rejected WhatsApp interactivity callback with an unverifiable signature");

                return Result.UNAUTHORIZED;
            }

            verifiedConnections.put(receiver, verifiedConnection);
        }

        for (RequestReply requestReply : requestReplies) {
            resolve(requestReply, verifiedConnections.get(requestReply.receiver()));
        }

        return otherMessages ? Result.HANDLED_PARTIALLY : Result.HANDLED;
    }

    private void answerUnusablePick(Message message, String rawBody, @Nullable String signature) {
        Map<String, ?> content = message.content();

        String replyId = fetchReplyId(WhatsAppPayloadUtils.asMap(content.get("interactive")));

        if (signature == null || replyId == null || fetchPick(replyId) == null) {
            return;
        }

        Receiver receiver = new Receiver(
            WhatsAppPayloadUtils.fetchPhoneNumberId(message.value()), TenantContext.getCurrentTenantId());

        VerifiedConnection verifiedConnection = findVerifiedConnection(receiver, rawBody, signature);

        if (verifiedConnection == null || verifiedConnection == UNAVAILABLE) {
            return;
        }

        log.info("A WhatsApp button or list row of a question has an unknown or expired id");

        whatsAppGraphClient.sendText(verifiedConnection.connection(), fetchSender(content), QUESTION_CLOSED_TEXT);
    }

    private void resolve(RequestReply requestReply, VerifiedConnection verifiedConnection) {
        String resumeId = requestReply.resumeId();
        String sender = requestReply.sender();
        QuestionButtonPayload.Pick pick = requestReply.pick();

        Responder responder = Responder.whatsApp(
            Objects.requireNonNullElse(sender, ""), requestReply.userName(), verifiedConnection.connectionIds());

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(
                requestReply.receiver()
                    .tenantId(),
                () -> pick == null
                    ? jobResumeFacade.resumeJob(resumeId, Map.of("approved", requestReply.approved()), responder)
                    : jobResumeFacade.resumeJobWithChoices(
                        resumeId, Map.of(pick.questionIndex(), List.of(pick.optionIndex())), responder));
        } catch (ApprovalInputException approvalInputException) {
            whatsAppGraphClient.sendText(
                verifiedConnection.connection(), sender,
                pick == null ? NOT_A_DECISION_TEXT : String.join("; ", approvalInputException.getErrors()));

            return;
        }

        if (outcome != JobResumeOutcome.OK) {
            log.warn(
                "WhatsApp in-place {} resolution returned {}", pick == null ? "approval" : "question", outcome);

            whatsAppGraphClient.sendText(
                verifiedConnection.connection(), sender,
                pick == null ? toReplyText(resumeId, outcome) : toQuestionReplyText(resumeId, outcome));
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

    private @Nullable RequestReply toRequestReply(Message message) {
        Map<String, ?> content = message.content();

        String replyId = fetchReplyId(WhatsAppPayloadUtils.asMap(content.get("interactive")));

        if (replyId == null) {
            return null;
        }

        QuestionButtonPayload.Pick pick = fetchPick(replyId);

        String resumeId;

        if (pick != null) {
            resumeId = resolveResumeId(pick.shortId());
        } else if (replyId.startsWith("a:") || replyId.startsWith("d:")) {
            resumeId = replyId.substring(2);
        } else {
            return null;
        }

        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (tenantId == null) {
            return null;
        }

        String sender = fetchSender(content);

        return new RequestReply(
            replyId.startsWith("a:"), pick,
            new Receiver(WhatsAppPayloadUtils.fetchPhoneNumberId(message.value()), tenantId), resumeId, sender,
            WhatsAppPayloadUtils.fetchContactName(message.value(), sender));
    }

    private static QuestionButtonPayload.@Nullable Pick fetchPick(String replyId) {
        return QuestionButtonPayload.parse(replyId)
            .filter(QuestionButtonPayload.Pick.class::isInstance)
            .map(QuestionButtonPayload.Pick.class::cast)
            .orElse(null);
    }

    private static @Nullable String fetchReplyId(@Nullable Map<String, ?> interactive) {
        if (interactive == null) {
            return null;
        }

        for (String replyType : REPLY_TYPES) {
            Map<String, ?> reply = WhatsAppPayloadUtils.asMap(interactive.get(replyType));

            if (reply != null && reply.get("id") instanceof String replyId && replyId.length() >= 3) {
                return replyId;
            }
        }

        return null;
    }

    private static @Nullable String fetchSender(Map<String, ?> content) {
        List<String> senderIds = WhatsAppPayloadUtils.getSenderIds(content);

        return senderIds.isEmpty() ? null : senderIds.getFirst();
    }

    private String toQuestionReplyText(String resumeId, JobResumeOutcome outcome) {
        return switch (outcome) {
            case GONE -> QUESTION_CLOSED_TEXT;
            case JOB_FAILED -> QUESTION_JOB_FAILED_TEXT;
            case NOT_ALLOWED -> JobResumeFacade.NOT_ALLOWED_TEXT;
            case INVALID_ID -> approvalResolutionLookup.isQueued(resumeId)
                ? QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT : QUESTION_NOT_READY_TEXT;
            case OK, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED -> QUESTION_NOT_READY_TEXT;
        };
    }

    private String toReplyText(String resumeId, JobResumeOutcome outcome) {
        return switch (outcome) {
            case GONE -> switch (approvalResolutionLookup.describe(resumeId)) {
                case RESOLVED -> ALREADY_RESOLVED_TEXT;
                case EXPIRED -> EXPIRED_TEXT;
                case UNAVAILABLE -> NO_LONGER_AVAILABLE_TEXT;
            };
            case NOT_YET_SUSPENDED -> JobResumeFacade.NOT_YET_SUSPENDED_TEXT;
            case REVIEWER_REQUIRED -> REVIEWER_REQUIRED_TEXT;
            case NOT_ALLOWED -> JobResumeFacade.NOT_ALLOWED_TEXT;
            case INVALID_ID -> approvalResolutionLookup.isQueued(resumeId)
                ? WAITING_FOR_ANOTHER_STEP_TEXT : NO_LONGER_AVAILABLE_TEXT;
            case OK, JOB_FAILED, STREAMING_NOT_ALLOWED -> NO_LONGER_AVAILABLE_TEXT;
        };
    }

    private @Nullable String resolveResumeId(String shortId) {
        if (approvalTokens == null) {
            return null;
        }

        return approvalTokens.parseShortToken(shortId)
            .orElse(null);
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
            return null;
        }
    }

    private @Nullable VerifiedConnection findVerifiedConnection(
        Receiver receiver, String rawBody, String signature) {

        return TenantContext.callWithTenantId(receiver.tenantId(), () -> {
            boolean enumerationFailed = false;
            List<Connection> connections = new ArrayList<>();

            for (PlatformType platformType : PlatformType.values()) {
                try {
                    for (Connection connection : connectionService.getConnections("whatsApp", 1, platformType)) {
                        if (WhatsAppRequestVerifier.isSigned(connection, rawBody, signature)) {
                            connections.add(connection);
                        }
                    }
                } catch (Exception exception) {
                    log.warn("Could not enumerate {} WhatsApp connections", platformType, exception);

                    enumerationFailed = true;
                }
            }

            if (!connections.isEmpty()) {
                connections.sort(
                    Comparator.comparing(
                        connection -> !WhatsAppRequestVerifier.isSentTo(connection, receiver.phoneNumberId())));

                return VerifiedConnection.of(connections);
            }

            return enumerationFailed ? UNAVAILABLE : null;
        });
    }

    private record Receiver(@Nullable String phoneNumberId, String tenantId) {
    }

    private record RequestReply(
        boolean approved, QuestionButtonPayload.@Nullable Pick pick, Receiver receiver, String resumeId,
        @Nullable String sender, @Nullable String userName) {
    }
}
