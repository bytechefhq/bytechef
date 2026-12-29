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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * @author Ivica Cardic
 */
public class WhatsAppInteractivityHandler {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppInteractivityHandler.class);

    private static final String GRAPH_API_URL = "https://graph.facebook.com/v25.0/";

    private static final String BUTTON_REPLY = "button_reply";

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

    private static final VerifiedConnection UNAVAILABLE = VerifiedConnection.unverified();

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final ConnectionService connectionService;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;
    private final RestClient restClient;

    @SuppressFBWarnings("EI")
    public WhatsAppInteractivityHandler(
        ApprovalResolutionLookup approvalResolutionLookup, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, @Nullable ApprovalTokens approvalTokens, RestClient restClient) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.connectionService = connectionService;
        this.jobResumeFacade = jobResumeFacade;
        this.approvalTokens = approvalTokens;
        this.restClient = restClient;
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
        if (!rawBody.contains(BUTTON_REPLY)) {
            return Result.IGNORED;
        }

        Map<String, ?> payload = parse(rawBody);

        if (payload == null) {
            return Result.IGNORED;
        }

        List<ApprovalReply> approvalReplies = new ArrayList<>();
        boolean otherMessages = false;

        for (Map<String, ?> entry : asMaps(payload.get("entry"))) {
            for (Map<String, ?> change : asMaps(entry.get("changes"))) {
                Map<String, ?> value = asMap(change.get("value"));

                if (value == null) {
                    continue;
                }

                for (Map<String, ?> message : asMaps(value.get("messages"))) {
                    ApprovalReply approvalReply = toApprovalReply(value, message);

                    if (approvalReply == null) {
                        otherMessages = true;
                    } else {
                        approvalReplies.add(approvalReply);
                    }
                }
            }
        }

        if (approvalReplies.isEmpty()) {
            return Result.IGNORED;
        }

        Map<String, VerifiedConnection> verifiedConnections = new HashMap<>();

        for (ApprovalReply approvalReply : approvalReplies) {
            String tenantId = approvalReply.tenantId();

            if (verifiedConnections.containsKey(tenantId)) {
                continue;
            }

            VerifiedConnection verifiedConnection =
                signature == null ? null : findVerifiedConnection(tenantId, rawBody, signature);

            if (verifiedConnection == UNAVAILABLE) {
                return Result.UNAVAILABLE;
            }

            if (verifiedConnection == null) {
                log.warn("Rejected WhatsApp interactivity callback with an unverifiable signature");

                return Result.UNAUTHORIZED;
            }

            verifiedConnections.put(tenantId, verifiedConnection);
        }

        for (ApprovalReply approvalReply : approvalReplies) {
            resolve(approvalReply, verifiedConnections.get(approvalReply.tenantId()));
        }

        return otherMessages ? Result.HANDLED_PARTIALLY : Result.HANDLED;
    }

    private void resolve(ApprovalReply approvalReply, VerifiedConnection verifiedConnection) {
        String resumeId = approvalReply.resumeId();

        Responder responder = Responder.whatsApp(
            Objects.requireNonNullElse(approvalReply.sender(), ""), approvalReply.userName(),
            verifiedConnection.connectionIds());

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(
                approvalReply.tenantId(),
                () -> jobResumeFacade.resumeJob(resumeId, Map.of("approved", approvalReply.approved()), responder));
        } catch (ApprovalInputException approvalInputException) {
            reply(verifiedConnection.connection(), approvalReply.sender(), NOT_A_DECISION_TEXT);

            return;
        }

        if (outcome != JobResumeOutcome.OK) {
            log.warn("WhatsApp in-place approval resolution returned {}", outcome);

            reply(verifiedConnection.connection(), approvalReply.sender(), toReplyText(resumeId, outcome));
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

    private @Nullable ApprovalReply toApprovalReply(Map<String, ?> value, Map<String, ?> message) {
        Map<String, ?> interactive = asMap(message.get("interactive"));
        Map<String, ?> buttonReply = interactive == null ? null : asMap(interactive.get(BUTTON_REPLY));

        if (buttonReply == null || !(buttonReply.get("id") instanceof String buttonId) || buttonId.length() < 3) {
            return null;
        }

        if (!buttonId.startsWith("a:") && !buttonId.startsWith("d:")) {
            return null;
        }

        String resumeId = buttonId.substring(2);

        String tenantId = resolveTenantId(resumeId);

        if (tenantId == null) {
            return null;
        }

        String sender = message.get("from") instanceof String from && !from.isBlank() ? from : null;

        return new ApprovalReply(
            buttonId.startsWith("a:"), resumeId, sender, tenantId, extractContactName(value, sender));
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

    private void reply(Connection connection, @Nullable String recipient, String text) {
        Map<String, ?> parameters = connection.getParameters();

        Object accessToken = parameters.get("systemUserAccessToken");
        Object phoneNumberId = parameters.get("phoneNumberId");

        if (!(accessToken instanceof String accessTokenString) || accessTokenString.isBlank() ||
            !(phoneNumberId instanceof String phoneNumberIdString) || phoneNumberIdString.isBlank() ||
            recipient == null) {

            log.warn("Could not reply to the WhatsApp approver: the connection or the callback lacks reply details");

            return;
        }

        try {
            restClient.post()
                .uri(GRAPH_API_URL + phoneNumberIdString + "/messages")
                .header("Authorization", "Bearer " + accessTokenString)
                .body(
                    Map.of(
                        "messaging_product", "whatsapp", "recipient_type", "individual", "to", recipient,
                        "type", "text", "text", Map.of("body", text)))
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException restClientResponseException) {
            log.warn(
                "Could not reply to the WhatsApp approver; Graph answered {}",
                restClientResponseException.getStatusCode());
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn("Could not reply to the WhatsApp approver: {}", exceptionClass.getName());
        }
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
        String tenantId, String rawBody, String signature) {

        return TenantContext.callWithTenantId(tenantId, () -> {
            byte[] signatureBytes = signature.getBytes(StandardCharsets.UTF_8);
            boolean enumerationFailed = false;
            List<Connection> connections = new ArrayList<>();

            for (PlatformType platformType : PlatformType.values()) {
                try {
                    for (Connection connection : connectionService.getConnections("whatsApp", 1, platformType)) {
                        Object appSecret = connection.getParameters()
                            .get("appSecret");

                        if (appSecret instanceof String appSecretString && !appSecretString.isBlank()) {
                            String expected = "sha256=" + hmacSha256Hex(appSecretString, rawBody);

                            if (MessageDigest.isEqual(
                                expected.getBytes(StandardCharsets.UTF_8), signatureBytes)) {

                                connections.add(connection);
                            }
                        }
                    }
                } catch (Exception exception) {
                    log.warn("Could not enumerate {} WhatsApp connections", platformType, exception);

                    enumerationFailed = true;
                }
            }

            if (!connections.isEmpty()) {
                return VerifiedConnection.of(connections);
            }

            return enumerationFailed ? UNAVAILABLE : null;
        });
    }

    private static String hmacSha256Hex(String secret, String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to compute the WhatsApp request signature", exception);
        }
    }

    private static @Nullable Map<String, ?> parse(String rawBody) {
        try {
            return JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return null;
        }
    }

    private static @Nullable String extractContactName(Map<String, ?> value, @Nullable String sender) {
        List<Map<String, ?>> contacts = asMaps(value.get("contacts"));

        Map<String, ?> contact = contacts.stream()
            .filter(curContact -> sender != null && sender.equals(curContact.get("wa_id")))
            .findFirst()
            .orElseGet(() -> contacts.isEmpty() ? null : contacts.getFirst());

        Map<String, ?> profile = contact == null ? null : asMap(contact.get("profile"));

        return profile != null && profile.get("name") instanceof String name && !name.isBlank() ? name : null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    private static List<Map<String, ?>> asMaps(@Nullable Object value) {
        List<Map<String, ?>> maps = new ArrayList<>();

        if (value instanceof List<?> list) {
            for (Object item : list) {
                Map<String, ?> map = asMap(item);

                if (map != null) {
                    maps.add(map);
                }
            }
        }

        return maps;
    }

    private record ApprovalReply(
        boolean approved, String resumeId, @Nullable String sender, String tenantId, @Nullable String userName) {
    }
}
