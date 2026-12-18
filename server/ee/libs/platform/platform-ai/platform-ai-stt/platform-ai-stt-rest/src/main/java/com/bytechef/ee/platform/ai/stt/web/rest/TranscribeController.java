/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.web.rest;

import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.ee.platform.ai.stt.service.TranscribeService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@ConditionalOnEEVersion
@ConditionalOnExpression("${bytechef.ai.copilot.enabled:false} and ${bytechef.ai.hub.enabled:false}")
class TranscribeController {

    private final TranscribeService transcribeService;

    @SuppressFBWarnings("EI2")
    TranscribeController(TranscribeService transcribeService) {
        this.transcribeService = transcribeService;
    }

    @PostMapping(value = "/api/platform/internal/ai/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TranscribeResponse transcribe(
        @RequestParam("file") MultipartFile file, @RequestParam("workspaceId") long workspaceId,
        @RequestParam("environmentId") int environmentId,
        @RequestParam(value = "locale", required = false) String locale) throws IOException {

        TranscriptResult result = transcribeService.transcribe(
            workspaceId, environmentId, file.getInputStream(), file.getContentType(), locale);

        return new TranscribeResponse(result.text(), result.durationMs(), result.detectedLocale());
    }

    record TranscribeResponse(String text, long durationMs, String detectedLocale) {
    }
}
