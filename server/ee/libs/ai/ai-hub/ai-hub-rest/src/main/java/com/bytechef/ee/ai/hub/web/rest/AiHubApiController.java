/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.rest;

import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
@ConditionalOnAiHub
public class AiHubApiController {

    private static final Logger log = LoggerFactory.getLogger(AiHubApiController.class);

    private final AiHubChatFacade chatFacade;

    @SuppressFBWarnings("EI")
    public AiHubApiController(AiHubChatFacade chatFacade) {
        this.chatFacade = chatFacade;
    }

    @Validated
    @PostMapping(value = "/ai/chat/ai_hub")
    public SseEmitter chat(@NonNull @RequestBody() AgUiParameters agUiParameters) {
        return chatFacade.startTurn(
            readWorkspaceId(agUiParameters), resolveMode(agUiParameters), resolveThreadId(agUiParameters),
            readLong(agUiParameters, AiHubStateKeys.ENVIRONMENT_ID), agUiParameters);
    }

    @GetMapping(value = "/ai/chat/ai_hub/{threadId}/attach")
    public SseEmitter attach(@PathVariable("threadId") String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing threadId");
        }

        return chatFacade.attachTurn(threadId);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(ConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("error", String.valueOf(exception.getMessage())));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("error", String.valueOf(exception.getMessage())));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(ForbiddenException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("error", String.valueOf(exception.getMessage())));
    }

    private static long readWorkspaceId(AgUiParameters agUiParameters) {
        Long workspaceId = readLong(agUiParameters, AiHubStateKeys.WORKSPACE_ID);

        if (workspaceId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing workspaceId in request state");
        }

        return workspaceId;
    }

    private static String resolveThreadId(AgUiParameters agUiParameters) {
        String threadId = agUiParameters.getThreadId();

        if (threadId == null || threadId.isBlank()) {
            threadId = readString(agUiParameters, AiHubStateKeys.THREAD_ID);
        }

        if (threadId == null || threadId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing threadId");
        }

        return threadId;
    }

    private static Mode resolveMode(AgUiParameters agUiParameters) {
        Object rawMode = readRaw(agUiParameters, "mode");

        if (!(rawMode instanceof String stringMode) || stringMode.isBlank()) {
            return Mode.ASK;
        }

        try {
            return Mode.valueOf(stringMode);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown mode: " + stringMode, exception);
        }
    }

    private static @Nullable Long readLong(AgUiParameters agUiParameters, String key) {
        Object raw = readRaw(agUiParameters, key);

        if (raw instanceof Number numberValue) {
            return numberValue.longValue();
        }

        if (raw instanceof String stringValue && !stringValue.isBlank()) {
            try {
                return Long.parseLong(stringValue);
            } catch (NumberFormatException exception) {
                log.warn("Malformed numeric value for state key '{}': '{}'", key, stringValue);

                return null;
            }
        }

        return null;
    }

    private static @Nullable String readString(AgUiParameters agUiParameters, String key) {
        Object raw = readRaw(agUiParameters, key);

        return raw == null ? null : raw.toString();
    }

    private static @Nullable Object readRaw(AgUiParameters agUiParameters, String key) {
        State state = agUiParameters.getState();

        if (state == null) {
            return null;
        }

        Map<String, Object> stateMap = state.getState();

        return stateMap == null ? null : stateMap.get(key);
    }
}
