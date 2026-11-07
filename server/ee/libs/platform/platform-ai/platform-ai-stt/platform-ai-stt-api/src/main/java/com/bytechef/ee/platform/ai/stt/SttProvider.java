/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface SttProvider {

    String getKey();

    TranscriptResult transcribe(TranscribeRequest request);

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record TranscribeRequest(
        InputStream audio,
        String mimeType,
        String locale,
        Map<String, Object> connectionParameters) {
    }

    record TranscriptResult(
        String text,
        long durationMs,
        String detectedLocale) {
    }
}
