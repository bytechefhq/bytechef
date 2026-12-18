/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.web.rest.service;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/ai-usage-service")
@ConditionalOnEEVersion
public class RemoteAiUsageServiceController {

    private final AiUsageService aiUsageService;

    @SuppressFBWarnings("EI")
    public RemoteAiUsageServiceController(AiUsageService aiUsageService) {
        this.aiUsageService = aiUsageService;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/save",
        consumes = {
            "application/json"
        })
    public ResponseEntity<Void> save(@RequestBody AiUsageEvent aiUsageEvent) {
        aiUsageService.save(aiUsageEvent);

        return ResponseEntity.noContent()
            .build();
    }
}
