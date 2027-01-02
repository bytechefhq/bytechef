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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.AbstractException;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.ratelimit.web.RequestLimitResponses;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.rest.AbstractWebhookTriggerController;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TelegramInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.TelegramTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppTypedAnswerHandler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMapAdapter;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Webhook trigger controller that handles incoming webhook requests from external services.
 *
 * @author Ivica Cardic
 */
@RestController
@CrossOrigin
@ConditionalOnWebhook
public class WebhookTriggerController extends AbstractWebhookTriggerController {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String HUB_SIGNATURE_HEADER = "X-Hub-Signature-256";
    private static final WorkflowNodeType MICROSOFT_TEAMS_BOT_TRIGGER_TYPE = new WorkflowNodeType(
        "microsoftTeamsBot", 1, "newMessage");
    private static final String SLACK_RETRY_NUMBER_HEADER = "X-Slack-Retry-Num";
    private static final String SLACK_SIGNATURE_HEADER = "X-Slack-Signature";
    private static final String SLACK_TIMESTAMP_HEADER = "X-Slack-Request-Timestamp";
    private static final String TELEGRAM_SECRET_TOKEN_HEADER = "X-Telegram-Bot-Api-Secret-Token";
    private static final WorkflowNodeType TELEGRAM_TRIGGER_TYPE = new WorkflowNodeType("telegram", 1, "newMessage");
    private static final WorkflowNodeType WHATS_APP_TRIGGER_TYPE =
        new WorkflowNodeType("whatsApp", 1, "messageReceived");

    private final ObjectProvider<MicrosoftTeamsBotInteractivityHandler> microsoftTeamsBotHandlerObjectProvider;
    private final ObjectProvider<MicrosoftTeamsBotTypedAnswerHandler> microsoftTeamsBotTypedAnswerHandlerObjectProvider;
    private final RequestLimiter requestLimiter;
    private final ObjectProvider<SlackTypedAnswerHandler> slackTypedAnswerHandlerObjectProvider;
    private final ObjectProvider<TelegramInteractivityHandler> telegramInteractivityHandlerObjectProvider;
    private final ObjectProvider<TelegramTypedAnswerHandler> telegramTypedAnswerHandlerObjectProvider;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;
    private final ObjectProvider<WhatsAppInteractivityHandler> whatsAppInteractivityHandlerObjectProvider;
    private final ObjectProvider<WhatsAppTypedAnswerHandler> whatsAppTypedAnswerHandlerObjectProvider;

    @SuppressFBWarnings("EI")
    public WebhookTriggerController(
        ApplicationProperties applicationProperties, TempFileStorage tempFileStorage,
        WebhookWorkflowExecutor webhookWorkflowExecutor, RequestLimiter requestLimiter,
        ObjectProvider<MicrosoftTeamsBotInteractivityHandler> microsoftTeamsBotHandlerObjectProvider,
        ObjectProvider<MicrosoftTeamsBotTypedAnswerHandler> microsoftTeamsBotTypedAnswerHandlerObjectProvider,
        ObjectProvider<SlackTypedAnswerHandler> slackTypedAnswerHandlerObjectProvider,
        ObjectProvider<TelegramInteractivityHandler> telegramInteractivityHandlerObjectProvider,
        ObjectProvider<TelegramTypedAnswerHandler> telegramTypedAnswerHandlerObjectProvider,
        ObjectProvider<WhatsAppInteractivityHandler> whatsAppInteractivityHandlerObjectProvider,
        ObjectProvider<WhatsAppTypedAnswerHandler> whatsAppTypedAnswerHandlerObjectProvider) {

        super(applicationProperties.getPublicUrl(), tempFileStorage, webhookWorkflowExecutor);

        this.microsoftTeamsBotHandlerObjectProvider = microsoftTeamsBotHandlerObjectProvider;
        this.microsoftTeamsBotTypedAnswerHandlerObjectProvider = microsoftTeamsBotTypedAnswerHandlerObjectProvider;
        this.requestLimiter = requestLimiter;
        this.slackTypedAnswerHandlerObjectProvider = slackTypedAnswerHandlerObjectProvider;
        this.telegramInteractivityHandlerObjectProvider = telegramInteractivityHandlerObjectProvider;
        this.telegramTypedAnswerHandlerObjectProvider = telegramTypedAnswerHandlerObjectProvider;
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
        this.whatsAppInteractivityHandlerObjectProvider = whatsAppInteractivityHandlerObjectProvider;
        this.whatsAppTypedAnswerHandlerObjectProvider = whatsAppTypedAnswerHandlerObjectProvider;
    }

    /**
     * Executes a workflow based on the provided webhook trigger. Supports HEAD, GET, and POST HTTP methods for
     * triggering different behaviors within the workflow.
     *
     * <p>
     * <b>Security Note:</b> CSRF protection is intentionally disabled for this endpoint. Webhook callbacks from
     * external services cannot include CSRF tokens. Security is maintained through webhook secret validation and
     * signature verification as implemented by individual webhook trigger components.
     *
     * @param id                  the unique identifier of the workflow execution, extracted from the path variable.
     * @param httpServletRequest  the HTTP request object containing client request details and metadata.
     * @param httpServletResponse the HTTP response object to send responses back to the client.
     * @return a {@link ResponseEntity} object representing the outcome of the workflow execution.
     */
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    @RequestMapping(
        method = {
            RequestMethod.HEAD, RequestMethod.GET, RequestMethod.POST
        },
        value = "/webhooks/{id}")
    public ResponseEntity<?> executeWorkflow(
        @PathVariable String id, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {

        WorkflowExecutionId workflowExecutionId = parseWorkflowExecutionId(id);

        return callWithTenantId(workflowExecutionId.getTenantId(), () -> {
            Optional<WebhookTriggerFlags> pendingWebhookTriggerFlags =
                webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(workflowExecutionId);

            if (pendingWebhookTriggerFlags.isPresent()) {
                return doValidatePendingEnable(
                    workflowExecutionId, pendingWebhookTriggerFlags.get(), httpServletRequest);
            }

            ResponseEntity<?> responseEntity;
            WebhookRequest signedWebhookRequest = null;
            String signature = httpServletRequest.getHeader(HUB_SIGNATURE_HEADER);

            if (signature != null && Objects.equals(httpServletRequest.getMethod(), RequestMethod.POST.name())) {
                signedWebhookRequest = getWebhookRequest(
                    httpServletRequest, webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId));

                WhatsAppInteractivityHandler.Result result = resolveWhatsAppApproval(signedWebhookRequest, signature);

                if (result.isFinal()) {
                    return ResponseEntity.status(result.getStatus())
                        .build();
                }

                TypedAnswerResolver.Result typedAnswerResult = resolveWhatsAppTypedAnswer(
                    workflowExecutionId, signedWebhookRequest, signature);

                if (typedAnswerResult.isFinal()) {
                    return ResponseEntity.status(typedAnswerResult.getStatus())
                        .build();
                }
            }

            if (httpServletRequest.getHeader(SLACK_SIGNATURE_HEADER) != null &&
                Objects.equals(httpServletRequest.getMethod(), RequestMethod.POST.name())) {

                if (signedWebhookRequest == null) {
                    signedWebhookRequest = getWebhookRequest(
                        httpServletRequest, webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId));
                }

                TypedAnswerResolver.Result result = resolveSlackTypedAnswer(
                    signedWebhookRequest, httpServletRequest);

                if (result.isFinal()) {
                    return ResponseEntity.status(result.getStatus())
                        .build();
                }
            }

            String telegramSecretToken = fetchTelegramSecretToken(workflowExecutionId, httpServletRequest);

            if (telegramSecretToken != null) {
                if (signedWebhookRequest == null) {
                    signedWebhookRequest = getWebhookRequest(
                        httpServletRequest, webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId));
                }

                HttpStatus httpStatus = resolveTelegramPress(signedWebhookRequest, telegramSecretToken);

                if (httpStatus != null) {
                    return ResponseEntity.status(httpStatus)
                        .build();
                }

                TypedAnswerResolver.Result result = resolveTelegramTypedAnswer(
                    signedWebhookRequest, telegramSecretToken);

                if (result.isFinal()) {
                    return ResponseEntity.status(result.getStatus())
                        .build();
                }
            }

            String microsoftTeamsBotAuthorization = fetchMicrosoftTeamsBotAuthorization(
                workflowExecutionId, httpServletRequest);

            if (microsoftTeamsBotAuthorization != null) {
                if (signedWebhookRequest == null) {
                    signedWebhookRequest = getWebhookRequest(
                        httpServletRequest, webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId));
                }

                MicrosoftTeamsBotInteractivityHandler.Result result = resolveMicrosoftTeamsBotAnswer(
                    signedWebhookRequest, microsoftTeamsBotAuthorization);

                if (result != null && result.handled()) {
                    return ResponseEntity.status(result.status())
                        .body(result.body());
                }

                TypedAnswerResolver.Result typedAnswerResult = resolveMicrosoftTeamsBotTypedAnswer(
                    signedWebhookRequest, microsoftTeamsBotAuthorization);

                if (typedAnswerResult.isFinal()) {
                    return ResponseEntity.status(typedAnswerResult.getStatus())
                        .build();
                }
            }

            boolean head = Objects.equals(httpServletRequest.getMethod(), RequestMethod.HEAD.name());
            boolean disabled = webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId);

            if (head || disabled) {
                WebhookTriggerFlags webhookTriggerFlags =
                    webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId);

                WebhookRequest webhookRequest = signedWebhookRequest == null
                    ? getWebhookRequest(httpServletRequest, webhookTriggerFlags) : signedWebhookRequest;

                if (webhookTriggerFlags.workflowSyncOnEnableValidation()) {
                    responseEntity = doValidateOnEnable(workflowExecutionId, webhookRequest);
                } else if (disabled && (!head || webhookTriggerFlags.workflowSyncExecution())) {
                    responseEntity = ResponseEntity.status(HttpStatus.GONE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("detail", "Workflow is disabled."));
                } else {
                    responseEntity = ResponseEntity.ok()
                        .build();
                }
            } else {
                RateLimitDecision rateLimitDecision = tryConsumeRequest(workflowExecutionId);

                if (!rateLimitDecision.allowed()) {
                    return RequestLimitResponses.toResponseEntity(rateLimitDecision);
                }

                responseEntity = doProcessTrigger(
                    workflowExecutionId, signedWebhookRequest, httpServletRequest, httpServletResponse);
            }

            return responseEntity;
        });
    }

    /**
     * Handles Server-Sent Events (SSE) streaming for workflow execution based on the webhook trigger. This method
     * configures a REST endpoint to stream events in real time to the client.
     *
     * <p>
     * <b>Security Note:</b> CSRF protection is intentionally disabled for this endpoint. Webhook callbacks from
     * external services cannot include CSRF tokens. Security is maintained through webhook secret validation and
     * signature verification as implemented by individual webhook trigger components.
     *
     * @param id                 the unique identifier of the workflow execution, extracted from the path variable.
     * @param httpServletRequest the HTTP request object containing client request details and metadata.
     * @return an {@link SseEmitter} object that streams events to the client, or {@code null} when the request was
     *         answered without a run.
     */
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    @RequestMapping(
        method = {
            RequestMethod.GET, RequestMethod.POST
        }, value = "/webhooks/{id}/sse",
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public @Nullable SseEmitter sseStreamWorkflow(
        @PathVariable String id, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse)
        throws Exception {

        SseEmitter emitter = new SseEmitter(TimeUnit.MINUTES.toMillis(30));
        WorkflowExecutionId workflowExecutionId = parseWorkflowExecutionId(id);

        return callWithTenantId(workflowExecutionId.getTenantId(), () -> {
            SseEmitterStreamBridge bridge = new SseEmitterStreamBridge(emitter);

            WebhookTriggerFlags webhookTriggerFlags = webhookWorkflowExecutor.getWebhookTriggerFlags(
                workflowExecutionId);
            WebhookRequest webhookRequest = getWebhookRequest(httpServletRequest, webhookTriggerFlags);

            String microsoftTeamsBotAuthorization = fetchMicrosoftTeamsBotAuthorization(
                workflowExecutionId, httpServletRequest);

            if (microsoftTeamsBotAuthorization != null) {
                MicrosoftTeamsBotInteractivityHandler.Result result = resolveMicrosoftTeamsBotAnswer(
                    webhookRequest, microsoftTeamsBotAuthorization);

                if (result != null && result.handled()) {
                    writeResult(result, httpServletResponse);

                    return null;
                }

                TypedAnswerResolver.Result typedAnswerResult = resolveMicrosoftTeamsBotTypedAnswer(
                    webhookRequest, microsoftTeamsBotAuthorization);

                if (typedAnswerResult.isFinal()) {
                    httpServletResponse.setStatus(typedAnswerResult.getStatus());

                    return null;
                }
            }

            RateLimitDecision rateLimitDecision = tryConsumeStreamingRequest(workflowExecutionId);

            if (!rateLimitDecision.allowed()) {
                RequestLimitResponses.write(rateLimitDecision, httpServletResponse);

                return null;
            }

            webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, bridge);

            return emitter;
        });
    }

    private static <V> V callWithTenantId(String tenantId, Callable<V> callable) {
        try {
            return TenantContext.callWithTenantId(tenantId, callable);
        } catch (RuntimeException runtimeException) {
            if (runtimeException.getCause() instanceof AbstractException abstractException) {
                throw abstractException;
            }

            throw runtimeException;
        }
    }

    private static WorkflowExecutionId parseWorkflowExecutionId(String id) {
        try {
            return WorkflowExecutionId.parse(id);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook id", illegalArgumentException);
        }
    }

    private ResponseEntity<?> doValidateOnEnable(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {

        return toValidationResponseEntity(
            webhookWorkflowExecutor.validateOnEnable(workflowExecutionId, webhookRequest));
    }

    private ResponseEntity<?> doValidatePendingEnable(
        WorkflowExecutionId workflowExecutionId, WebhookTriggerFlags webhookTriggerFlags,
        HttpServletRequest httpServletRequest) throws IOException, ServletException {

        if (!webhookTriggerFlags.workflowSyncOnEnableValidation()) {
            return ResponseEntity.ok()
                .build();
        }

        WebhookRequest webhookRequest = getWebhookRequest(httpServletRequest, webhookTriggerFlags);

        return toValidationResponseEntity(
            webhookWorkflowExecutor.validatePendingEnable(workflowExecutionId, webhookRequest));
    }

    private @Nullable String fetchMicrosoftTeamsBotAuthorization(
        WorkflowExecutionId workflowExecutionId, HttpServletRequest httpServletRequest) {

        if (!Objects.equals(httpServletRequest.getMethod(), RequestMethod.POST.name())) {
            return null;
        }

        List<String> authorizationHeaders = Collections.list(
            httpServletRequest.getHeaders(HttpHeaders.AUTHORIZATION));

        if (authorizationHeaders.size() != 1) {
            return null;
        }

        String authorizationHeader = authorizationHeaders.getFirst();

        if (!authorizationHeader.startsWith(BEARER_PREFIX)) {
            return null;
        }

        return MICROSOFT_TEAMS_BOT_TRIGGER_TYPE.equals(webhookWorkflowExecutor.getTriggerType(workflowExecutionId))
            ? authorizationHeader : null;
    }

    private MicrosoftTeamsBotInteractivityHandler.@Nullable Result resolveMicrosoftTeamsBotAnswer(
        WebhookRequest webhookRequest, String authorization) {

        MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler =
            microsoftTeamsBotHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (microsoftTeamsBotInteractivityHandler == null || rawContent == null) {
            return null;
        }

        return microsoftTeamsBotInteractivityHandler.handle(rawContent, authorization);
    }

    private TypedAnswerResolver.Result resolveMicrosoftTeamsBotTypedAnswer(
        WebhookRequest webhookRequest, String authorization) {

        MicrosoftTeamsBotTypedAnswerHandler microsoftTeamsBotTypedAnswerHandler =
            microsoftTeamsBotTypedAnswerHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (microsoftTeamsBotTypedAnswerHandler == null || rawContent == null) {
            return TypedAnswerResolver.Result.PASSED_ON;
        }

        return microsoftTeamsBotTypedAnswerHandler.handle(rawContent, authorization);
    }

    private TypedAnswerResolver.Result resolveSlackTypedAnswer(
        WebhookRequest webhookRequest, HttpServletRequest httpServletRequest) {

        SlackTypedAnswerHandler slackTypedAnswerHandler = slackTypedAnswerHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (slackTypedAnswerHandler == null || rawContent == null) {
            return TypedAnswerResolver.Result.PASSED_ON;
        }

        return slackTypedAnswerHandler.handle(
            rawContent, httpServletRequest.getHeader(SLACK_TIMESTAMP_HEADER),
            httpServletRequest.getHeader(SLACK_SIGNATURE_HEADER),
            NumberUtils.toInt(httpServletRequest.getHeader(SLACK_RETRY_NUMBER_HEADER), 0));
    }

    private RateLimitDecision tryConsumeRequest(WorkflowExecutionId workflowExecutionId) {
        if (!requestLimiter.isLimited(RequestLimitType.SYNC)) {
            return RateLimitDecision.ALLOWED;
        }

        webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId);

        return requestLimiter.tryConsume(RequestLimitType.SYNC);
    }

    private RateLimitDecision tryConsumeStreamingRequest(WorkflowExecutionId workflowExecutionId) {
        if (requestLimiter.isLimited(RequestLimitType.SYNC) &&
            !webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)) {

            return requestLimiter.tryConsume(RequestLimitType.SYNC);
        }

        return RateLimitDecision.ALLOWED;
    }

    private @Nullable String fetchTelegramSecretToken(
        WorkflowExecutionId workflowExecutionId, HttpServletRequest httpServletRequest) {

        String secretToken = httpServletRequest.getHeader(TELEGRAM_SECRET_TOKEN_HEADER);

        if (secretToken == null || !Objects.equals(httpServletRequest.getMethod(), RequestMethod.POST.name())) {
            return null;
        }

        return TELEGRAM_TRIGGER_TYPE.equals(webhookWorkflowExecutor.getTriggerType(workflowExecutionId))
            ? secretToken : null;
    }

    private @Nullable HttpStatus resolveTelegramPress(WebhookRequest webhookRequest, String secretToken) {
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (rawContent == null || !TelegramInteractivityHandler.isPress(rawContent)) {
            return null;
        }

        TelegramInteractivityHandler telegramInteractivityHandler =
            telegramInteractivityHandlerObjectProvider.getIfAvailable();

        if (telegramInteractivityHandler == null) {
            return HttpStatus.OK;
        }

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handleFromTrigger(
            rawContent, secretToken);

        return result == TelegramInteractivityHandler.Result.UNAVAILABLE
            ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.OK;
    }

    private TypedAnswerResolver.Result resolveWhatsAppTypedAnswer(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, String signature) {

        WhatsAppTypedAnswerHandler whatsAppTypedAnswerHandler =
            whatsAppTypedAnswerHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (whatsAppTypedAnswerHandler == null || rawContent == null ||
            !WHATS_APP_TRIGGER_TYPE.equals(webhookWorkflowExecutor.getTriggerType(workflowExecutionId))) {

            return TypedAnswerResolver.Result.PASSED_ON;
        }

        return whatsAppTypedAnswerHandler.handle(rawContent, signature);
    }

    private TypedAnswerResolver.Result resolveTelegramTypedAnswer(WebhookRequest webhookRequest, String secretToken) {
        TelegramTypedAnswerHandler telegramTypedAnswerHandler =
            telegramTypedAnswerHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (telegramTypedAnswerHandler == null || rawContent == null) {
            return TypedAnswerResolver.Result.PASSED_ON;
        }

        return telegramTypedAnswerHandler.handle(rawContent, secretToken);
    }

    private static void writeResult(
        MicrosoftTeamsBotInteractivityHandler.Result result, HttpServletResponse httpServletResponse)
        throws IOException {

        httpServletResponse.setStatus(result.status());

        if (result.body() == null) {
            return;
        }

        String json = JsonUtils.write(result.body());

        httpServletResponse.setContentType(MediaType.APPLICATION_JSON_VALUE);

        OutputStream outputStream = httpServletResponse.getOutputStream();

        outputStream.write(json.getBytes(StandardCharsets.UTF_8));
    }

    private static ResponseEntity<?> toValidationResponseEntity(WebhookValidateResponse response) {
        return ResponseEntity.status(response.status())
            .headers(
                response.headers() == null
                    ? null
                    : HttpHeaders.readOnlyHttpHeaders(new MultiValueMapAdapter<>(response.headers())))
            .body(response.body());
    }

    private WhatsAppInteractivityHandler.Result resolveWhatsAppApproval(
        WebhookRequest webhookRequest, String signature) {

        WhatsAppInteractivityHandler whatsAppInteractivityHandler =
            whatsAppInteractivityHandlerObjectProvider.getIfAvailable();
        WebhookBody body = webhookRequest.body();

        String rawContent = body == null ? null : body.getRawContent();

        if (whatsAppInteractivityHandler == null || rawContent == null) {
            return WhatsAppInteractivityHandler.Result.IGNORED;
        }

        return whatsAppInteractivityHandler.handle(rawContent, signature);
    }
}
