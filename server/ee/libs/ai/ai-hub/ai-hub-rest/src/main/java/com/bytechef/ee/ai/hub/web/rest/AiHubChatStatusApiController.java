/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import com.bytechef.ee.ai.hub.facade.AiHubChatStatusFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
@ConditionalOnAiHub
public class AiHubChatStatusApiController {

    private static final int MAX_THREAD_IDS = 50;

    private final AiHubChatStatusFacade aiHubChatStatusFacade;

    @SuppressFBWarnings("EI")
    public AiHubChatStatusApiController(AiHubChatStatusFacade aiHubChatStatusFacade) {
        this.aiHubChatStatusFacade = aiHubChatStatusFacade;
    }

    @GetMapping(value = "/ai/chat/ai_hub/status")
    public List<AiHubChatStatusDTO> getChatStatuses(@RequestParam("threadIds") List<String> threadIds) {
        if (threadIds.size() > MAX_THREAD_IDS) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "At most " + MAX_THREAD_IDS + " thread ids are allowed");
        }

        return aiHubChatStatusFacade.getChatStatuses(threadIds);
    }
}
