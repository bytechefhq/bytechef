/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.service;

import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TranscribeService {

    TranscriptResult transcribe(
        long workspaceId, int environmentId, InputStream audio, @Nullable String mimeType, @Nullable String locale);
}
