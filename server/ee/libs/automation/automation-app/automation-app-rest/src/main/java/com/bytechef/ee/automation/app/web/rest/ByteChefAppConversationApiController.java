/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatEmitterListener;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.web.rest.ByteChefAppConversationApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal/bytechef-app-instances")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ByteChefAppConversationApiController extends AbstractByteChefAppApiController {

    private static final Duration STREAM_TIME_RESERVE = Duration.ofMinutes(1);

    private final AppConversationFacade appConversationFacade;
    private final ApplicationProperties applicationProperties;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final ByteChefAppCallRequestReader byteChefAppCallRequestReader;

    @SuppressFBWarnings("EI")
    public ByteChefAppConversationApiController(
        AppConversationFacade appConversationFacade, ApplicationProperties applicationProperties,
        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer, ObjectMapper objectMapper) {

        this.appConversationFacade = appConversationFacade;
        this.applicationProperties = applicationProperties;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(applicationProperties, objectMapper);
    }

    @PostMapping(
        path = "/{id}/conversations/{conversationId}/requests/{requestId}/answer",
        consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AppConversationMessageDTO> answerRequest(
        @PathVariable long id, @PathVariable String conversationId, @PathVariable String requestId,
        InputStream inputStream) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        AppChatRequestDecision appChatRequestDecision = byteChefAppCallRequestReader.readDecision(inputStream);

        return toJsonResponse(
            HttpStatus.ACCEPTED,
            runAs(
                appPrincipal,
                () -> appConversationFacade.answerRequest(conversationId, requestId, appChatRequestDecision)));
    }

    @DeleteMapping("/{id}/conversations/{conversationId}")
    public ResponseEntity<Void> deleteConversation(@PathVariable long id, @PathVariable String conversationId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        runAs(appPrincipal, () -> {
            appConversationFacade.deleteConversation(conversationId);

            return true;
        });

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/{id}/agents/{agentKey}/chat")
    public ResponseEntity<AppChatDTO> getChat(@PathVariable long id, @PathVariable String agentKey) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        return toJsonResponse(HttpStatus.OK, runAs(appPrincipal, () -> appConversationFacade.getChat(agentKey)));
    }

    @GetMapping("/{id}/conversations/{conversationId}")
    public ResponseEntity<AppConversationDTO> getConversation(
        @PathVariable long id, @PathVariable String conversationId) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        return toJsonResponse(
            HttpStatus.OK, runAs(appPrincipal, () -> appConversationFacade.getConversation(conversationId)));
    }

    @GetMapping("/{id}/agents/{agentKey}/conversations")
    public ResponseEntity<List<AppConversationSummaryDTO>> getConversations(
        @PathVariable long id, @PathVariable String agentKey) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        return toJsonResponse(
            HttpStatus.OK, runAs(appPrincipal, () -> appConversationFacade.getConversations(agentKey)));
    }

    @GetMapping(path = "/{id}/conversations/{conversationId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> getEvents(@PathVariable long id, @PathVariable String conversationId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        Duration streamTimeLimit = getStreamTimeLimit();

        SseEmitter sseEmitter = new SseEmitter(streamTimeLimit.toMillis());

        AppChatListener appChatListener = new AppChatEmitterListener(
            sseEmitter, () -> canUse(id, appPrincipal.tenantId(), authentication));

        Runnable closeListener = runAs(
            appPrincipal, () -> appConversationFacade.listen(conversationId, appChatListener));

        sseEmitter.onCompletion(closeListener);
        sseEmitter.onError(throwable -> closeListener.run());
        sseEmitter.onTimeout(() -> {
            closeListener.run();

            sseEmitter.complete();
        });

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.TEXT_EVENT_STREAM)
            .header("X-Accel-Buffering", "no")
            .body(sseEmitter);
    }

    @PostMapping(
        path = "/{id}/agents/{agentKey}/conversations/{conversationId}/messages",
        consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AppConversationMessageDTO> sendMessage(
        @PathVariable long id, @PathVariable String agentKey, @PathVariable String conversationId,
        InputStream inputStream) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        ByteChefAppMessageRequest byteChefAppMessageRequest = byteChefAppCallRequestReader.readMessageRequest(
            inputStream);

        return toJsonResponse(
            HttpStatus.ACCEPTED,
            runAs(
                appPrincipal,
                () -> appConversationFacade.sendMessage(
                    agentKey, conversationId, byteChefAppMessageRequest.clientMessageId(),
                    byteChefAppMessageRequest.text(), byteChefAppMessageRequest.fileIds())));
    }

    @PostMapping("/{id}/conversations/{conversationId}/stop")
    public ResponseEntity<Void> stopAnswer(@PathVariable long id, @PathVariable String conversationId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        runAs(appPrincipal, () -> {
            appConversationFacade.stopAnswer(conversationId);

            return true;
        });

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    private boolean canUse(long id, String tenantId, Authentication authentication) {
        return TenantContext.callWithTenantId(tenantId, () -> SecurityUtils.runAs(authentication, () -> {
            try {
                byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

                return true;
            } catch (AccessDeniedException accessDeniedException) {
                return false;
            }
        }));
    }

    private Duration getStreamTimeLimit() {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        Duration answerTimeLimit = chat.getAnswerTimeLimit();

        return answerTimeLimit.plus(STREAM_TIME_RESERVE);
    }

    private static <T> ResponseEntity<T> toJsonResponse(HttpStatus httpStatus, T body) {
        return ResponseEntity.status(httpStatus)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(body);
    }
}
