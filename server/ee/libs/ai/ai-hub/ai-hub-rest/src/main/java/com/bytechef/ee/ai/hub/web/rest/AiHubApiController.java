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
import com.bytechef.commons.util.MapUtils;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.core.JacksonException;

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

    private final AiHubChatFacade aiHubChatFacade;

    @SuppressFBWarnings("EI")
    public AiHubApiController(AiHubChatFacade aiHubChatFacade) {
        this.aiHubChatFacade = aiHubChatFacade;
    }

    @Validated
    @PostMapping(value = "/ai/chat/ai_hub")
    public SseEmitter chat(@NonNull @RequestBody() AgUiParameters agUiParameters) {
        Map<String, Object> stateMap = getStateMap(agUiParameters);

        return aiHubChatFacade.startTurn(
            getWorkspaceId(stateMap), getMode(stateMap), getThreadId(agUiParameters, stateMap),
            getLong(stateMap, AiHubStateKeys.ENVIRONMENT_ID), agUiParameters);
    }

    @GetMapping(value = "/ai/chat/ai_hub/{threadId}/attach")
    public SseEmitter attach(
        @PathVariable("threadId") String threadId,
        @RequestParam("runId") String runId) {

        if (threadId == null || threadId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing threadId");
        }

        if (StringUtils.isBlank(runId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing runId");
        }

        return aiHubChatFacade.attachTurn(threadId, runId);
    }

    private static @Nullable Long getLong(Map<String, Object> stateMap, String key) {
        try {
            return MapUtils.getLong(stateMap, key);
        } catch (IllegalArgumentException | JacksonException exception) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Malformed numeric value for state key " + key, exception);
        }
    }

    private static Mode getMode(Map<String, Object> stateMap) {
        String mode = MapUtils.getString(stateMap, "mode");

        if (StringUtils.isBlank(mode)) {
            return Mode.ASK;
        }

        try {
            return Mode.valueOf(mode);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown mode: " + mode, exception);
        }
    }

    private static Map<String, Object> getStateMap(AgUiParameters agUiParameters) {
        State state = agUiParameters.getState();

        if (state == null || state.getState() == null) {
            return Map.of();
        }

        return state.getState();
    }

    private static String getThreadId(AgUiParameters agUiParameters, Map<String, Object> stateMap) {
        String threadId = agUiParameters.getThreadId();

        if (StringUtils.isBlank(threadId)) {
            threadId = MapUtils.getString(stateMap, AiHubStateKeys.THREAD_ID);
        }

        if (StringUtils.isBlank(threadId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing threadId");
        }

        return threadId;
    }

    private static long getWorkspaceId(Map<String, Object> stateMap) {
        Long workspaceId = getLong(stateMap, AiHubStateKeys.WORKSPACE_ID);

        if (workspaceId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing workspaceId in request state");
        }

        return workspaceId;
    }
}
