/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatEmitterListener;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.exception.AppErrorStatuses;
import com.bytechef.ee.automation.app.facade.AppChatFileFacade;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.security.AppCallRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppStreamAccess;
import com.bytechef.ee.automation.app.table.AppChatRequestDecisionReader;
import com.bytechef.ee.automation.app.table.AppFileNameHeader;
import com.bytechef.ee.automation.app.table.AppFileUploadRequests;
import com.bytechef.ee.automation.app.table.AppTableCallReader;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.util.DisconnectedClientHelper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppConversationApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.app:/api/app}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppConversationApiController extends AbstractAppApiController {

    private static final String ANSWER_PATH =
        "/agents/{agentKey}/conversations/{conversationId}/requests/{requestId}/answer";
    private static final String CHAT_PATH = "/agents/{agentKey}/chat";
    private static final String CONVERSATIONS_PATH = "/agents/{agentKey}/conversations";
    private static final String CONVERSATION_PATH = CONVERSATIONS_PATH + "/{conversationId}";
    private static final String EVENTS_PATH = CONVERSATION_PATH + "/events";
    private static final String FILES_PATH = "/agents/{agentKey}/files";
    private static final String FILE_PATH = FILES_PATH + "/{fileId}";
    private static final String INVALID_REQUEST_CODE = "INVALID_REQUEST";
    private static final int MAX_MESSAGE_BODY_BYTES = 65_536;
    private static final Set<String> MESSAGE_FIELDS = Set.of("clientMessageId", "fileIds", "text");
    private static final String MESSAGES_PATH = CONVERSATION_PATH + "/messages";
    private static final String STOP_PATH = CONVERSATION_PATH + "/stop";
    private static final Duration STREAM_TIME_RESERVE = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(AppConversationApiController.class);

    private final AppCallRateLimiter appCallRateLimiter;
    private final AppChatFileFacade appChatFileFacade;
    private final AppConversationFacade appConversationFacade;
    private final ApplicationProperties applicationProperties;
    private final AppStreamAccess appStreamAccess;
    private final AppTableCallReader appTableCallReader;

    @SuppressFBWarnings("EI2")
    public AppConversationApiController(
        AppCallRateLimiter appCallRateLimiter, AppChatFileFacade appChatFileFacade,
        AppConversationFacade appConversationFacade, ApplicationProperties applicationProperties,
        AppStreamAccess appStreamAccess, ObjectMapper objectMapper) {

        this.appCallRateLimiter = appCallRateLimiter;
        this.appChatFileFacade = appChatFileFacade;
        this.appConversationFacade = appConversationFacade;
        this.applicationProperties = applicationProperties;
        this.appStreamAccess = appStreamAccess;
        this.appTableCallReader = new AppTableCallReader(objectMapper);
    }

    @PostMapping(ANSWER_PATH)
    public ResponseEntity<Object> answerRequest(
        @PathVariable String agentKey, @PathVariable String conversationId, @PathVariable String requestId,
        HttpServletRequest httpServletRequest) throws HttpMediaTypeNotSupportedException, IOException {

        checkContentType(httpServletRequest);

        JsonNode bodyJsonNode = appTableCallReader.readBody(
            httpServletRequest.getInputStream(), MAX_MESSAGE_BODY_BYTES);

        AppChatRequestDecision appChatRequestDecision = AppChatRequestDecisionReader.read(bodyJsonNode);

        appConversationFacade.requireConversation(agentKey, conversationId);

        return toDataResponse(
            HttpStatus.ACCEPTED,
            appConversationFacade.answerRequest(conversationId, requestId, appChatRequestDecision));
    }

    @DeleteMapping(CONVERSATION_PATH)
    public ResponseEntity<Void> deleteConversation(
        @PathVariable String agentKey, @PathVariable String conversationId) {

        appConversationFacade.requireConversation(agentKey, conversationId);
        appConversationFacade.deleteConversation(conversationId);

        return toEmptyResponse();
    }

    @DeleteMapping(FILE_PATH)
    public ResponseEntity<Void> deleteFile(@PathVariable String agentKey, @PathVariable String fileId) {
        appChatFileFacade.requireAgent(agentKey);
        appChatFileFacade.deleteFile(fileId);

        return toEmptyResponse();
    }

    @GetMapping(CHAT_PATH)
    public ResponseEntity<Object> getChat(@PathVariable String agentKey) {
        countCall();

        return toDataResponse(HttpStatus.OK, appConversationFacade.getChat(agentKey));
    }

    @GetMapping(CONVERSATION_PATH)
    public ResponseEntity<Object> getConversation(@PathVariable String agentKey, @PathVariable String conversationId) {
        countCall();

        appConversationFacade.requireConversation(agentKey, conversationId);

        return toDataResponse(HttpStatus.OK, appConversationFacade.getConversation(conversationId));
    }

    @GetMapping(CONVERSATIONS_PATH)
    public ResponseEntity<Object> getConversations(@PathVariable String agentKey) {
        countCall();

        return toDataResponse(HttpStatus.OK, appConversationFacade.getConversations(agentKey));
    }

    @GetMapping(EVENTS_PATH)
    public ResponseEntity<SseEmitter> getEvents(
        @PathVariable String agentKey, @PathVariable String conversationId,
        @RequestHeader(name = AppStreamAccess.USER_TOKEN_HEADER, required = false) @Nullable String userToken) {

        AppPrincipal appPrincipal = AppPrincipal.getCurrent();

        appCallRateLimiter.countCall(appPrincipal);

        appConversationFacade.requireConversation(agentKey, conversationId);

        Duration streamTimeLimit = getStreamTimeLimit();

        SseEmitter sseEmitter = new SseEmitter(streamTimeLimit.toMillis());

        AppChatListener appChatListener = new AppChatEmitterListener(
            sseEmitter, () -> appStreamAccess.isAllowed(appPrincipal, userToken));

        Runnable closeListener = appConversationFacade.listen(conversationId, appChatListener);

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

    @GetMapping(FILE_PATH)
    public ResponseEntity<byte[]> getFile(@PathVariable String agentKey, @PathVariable String fileId) {
        countCall();

        appChatFileFacade.requireAgent(agentKey);

        AppChatFileContentDTO appChatFileContentDTO = appChatFileFacade.getFile(fileId);

        AppConversationFileType type = appChatFileContentDTO.type();
        ContentDisposition contentDisposition = ContentDisposition.attachment()
            .filename(appChatFileContentDTO.name(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(type.getMimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
            .header("Content-Security-Policy", "sandbox")
            .header("X-Content-Type-Options", "nosniff")
            .body(appChatFileContentDTO.content());
    }

    @PostMapping(MESSAGES_PATH)
    public ResponseEntity<Object> sendMessage(
        @PathVariable String agentKey, @PathVariable String conversationId, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException, IOException {

        checkContentType(httpServletRequest);

        JsonNode bodyJsonNode = appTableCallReader.readBody(
            httpServletRequest.getInputStream(), MAX_MESSAGE_BODY_BYTES);

        AppTableCallReader.requireFields(bodyJsonNode, MESSAGE_FIELDS);

        String clientMessageId = AppTableCallReader.readText(bodyJsonNode, "clientMessageId");
        String text = AppTableCallReader.readText(bodyJsonNode, "text");
        List<String> fileIds = readFileIds(bodyJsonNode);

        return toDataResponse(
            HttpStatus.ACCEPTED,
            appConversationFacade.sendMessage(agentKey, conversationId, clientMessageId, text, fileIds));
    }

    @PostMapping(STOP_PATH)
    public ResponseEntity<Void> stopAnswer(@PathVariable String agentKey, @PathVariable String conversationId) {
        appConversationFacade.requireConversation(agentKey, conversationId);
        appConversationFacade.stopAnswer(conversationId);

        return toEmptyResponse();
    }

    @PostMapping(FILES_PATH)
    public ResponseEntity<Object> uploadFile(@PathVariable String agentKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException, IOException {

        AppFileUploadRequests.readParameters(httpServletRequest);

        String name = AppFileNameHeader.read(httpServletRequest.getHeader(AppFileNameHeader.NAME));
        OptionalLong announcedLength = AppFileUploadRequests.getAnnouncedLength(httpServletRequest);

        AppChatFileDTO appChatFileDTO = appChatFileFacade.uploadFile(
            agentKey, name, announcedLength, httpServletRequest.getInputStream());

        return toDataResponse(HttpStatus.CREATED, appChatFileDTO);
    }

    @RequestMapping({
        CONVERSATION_PATH, FILE_PATH
    })
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfItemPaths() {
        return toMethodNotAllowedResponse("DELETE,GET");
    }

    @RequestMapping({
        CHAT_PATH, CONVERSATIONS_PATH, EVENTS_PATH
    })
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfGetPaths() {
        return toMethodNotAllowedResponse("GET");
    }

    @RequestMapping({
        ANSWER_PATH, FILES_PATH, MESSAGES_PATH, STOP_PATH
    })
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfPostPaths() {
        return toMethodNotAllowedResponse("POST");
    }

    @RequestMapping("/agents/**")
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleUnknownPath() {
        return toResponse(HttpStatus.NOT_FOUND, INVALID_REQUEST_CODE, "The path does not exist");
    }

    @Override
    public ResponseEntity<ErrorBody> handleConfigurationException(ConfigurationException configurationException) {
        return toErrorResponse(configurationException);
    }

    @ExceptionHandler(Exception.class)
    public @Nullable ResponseEntity<ErrorBody> handleException(Exception exception) {
        if (DisconnectedClientHelper.isClientDisconnectedException(exception)) {
            log.debug("The caller of a chat of an app hung up: {}", exception.getMessage());

            return null;
        }

        log.error("A chat call of an app failed", exception);

        return toResponse(HttpStatus.INTERNAL_SERVER_ERROR, "APP_EXECUTION_FAILED", "The call failed");
    }

    @Override
    public ResponseEntity<ErrorBody> handleExecutionException(AbstractException abstractException) {
        return toErrorResponse(abstractException);
    }

    @Override
    public ResponseEntity<ErrorBody> handleIllegalArgumentException(IllegalArgumentException illegalArgumentException) {
        log.debug("A chat call of an app was refused: {}", illegalArgumentException.getMessage());

        return toResponse(HttpStatus.BAD_REQUEST, INVALID_REQUEST_CODE, "The request could not be carried out");
    }

    private void countCall() {
        appCallRateLimiter.countCall(AppPrincipal.getCurrent());
    }

    private Duration getStreamTimeLimit() {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        Duration answerTimeLimit = chat.getAnswerTimeLimit();

        return answerTimeLimit.plus(STREAM_TIME_RESERVE);
    }

    private static List<String> readFileIds(JsonNode bodyJsonNode) {
        List<String> fileIds = new ArrayList<>();

        for (JsonNode fileIdJsonNode : AppTableCallReader.readElements(bodyJsonNode.get("fileIds"), "fileIds")) {
            if (!fileIdJsonNode.isString()) {
                throw AppTableCallReader.invalid("'fileIds' must have texts only");
            }

            fileIds.add(fileIdJsonNode.stringValue());
        }

        return fileIds;
    }

    private static ResponseEntity<Object> toDataResponse(HttpStatus httpStatus, Object body) {
        return ResponseEntity.status(httpStatus)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(body);
    }

    private static ResponseEntity<Void> toEmptyResponse() {
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    private ResponseEntity<ErrorBody> toErrorResponse(AbstractException abstractException) {
        if (!App.class.equals(abstractException.getEntityClass()) ||
            AppErrorStatuses.toHttpStatus(abstractException.getErrorKey()) == HttpStatus.INTERNAL_SERVER_ERROR) {

            return handleException(abstractException);
        }

        return translate(abstractException);
    }
}
