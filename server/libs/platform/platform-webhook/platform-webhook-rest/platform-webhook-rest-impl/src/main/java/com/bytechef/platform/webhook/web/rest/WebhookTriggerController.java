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

import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.AbstractException;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.rest.AbstractWebhookTriggerController;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppInteractivityHandler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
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

    private static final String HUB_SIGNATURE_HEADER = "X-Hub-Signature-256";

    private final WebhookWorkflowExecutor webhookWorkflowExecutor;
    private final ObjectProvider<WhatsAppInteractivityHandler> whatsAppInteractivityHandlerObjectProvider;

    @SuppressFBWarnings("EI")
    public WebhookTriggerController(
        ApplicationProperties applicationProperties, TempFileStorage tempFileStorage,
        WebhookWorkflowExecutor webhookWorkflowExecutor,
        ObjectProvider<WhatsAppInteractivityHandler> whatsAppInteractivityHandlerObjectProvider) {

        super(applicationProperties.getPublicUrl(), tempFileStorage, webhookWorkflowExecutor);

        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
        this.whatsAppInteractivityHandlerObjectProvider = whatsAppInteractivityHandlerObjectProvider;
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
     * @return an {@link SseEmitter} object that streams events to the client.
     */
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    @RequestMapping(
        method = {
            RequestMethod.GET, RequestMethod.POST
        }, value = "/webhooks/{id}/sse",
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sseStreamWorkflow(@PathVariable String id, HttpServletRequest httpServletRequest)
        throws Exception {

        SseEmitter emitter = new SseEmitter(TimeUnit.MINUTES.toMillis(30));
        WorkflowExecutionId workflowExecutionId = parseWorkflowExecutionId(id);

        return callWithTenantId(workflowExecutionId.getTenantId(), () -> {
            SseEmitterStreamBridge bridge = new SseEmitterStreamBridge(emitter);

            WebhookTriggerFlags webhookTriggerFlags = webhookWorkflowExecutor.getWebhookTriggerFlags(
                workflowExecutionId);
            WebhookRequest webhookRequest = getWebhookRequest(httpServletRequest, webhookTriggerFlags);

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
