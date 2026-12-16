/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.file.storage;

import com.bytechef.file.storage.domain.FileEntry;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalFileStorage {

    void deleteTranscriptFile(FileEntry transcriptFile);

    byte[] readTranscriptFile(FileEntry transcriptFile);

    FileEntry storeTranscriptFile(String filename, byte[] content);
}
