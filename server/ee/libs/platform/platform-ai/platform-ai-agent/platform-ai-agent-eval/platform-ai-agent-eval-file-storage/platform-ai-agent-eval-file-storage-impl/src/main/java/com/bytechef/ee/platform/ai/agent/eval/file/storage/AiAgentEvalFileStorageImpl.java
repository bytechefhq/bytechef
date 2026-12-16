/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.file.storage;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiAgentEvalFileStorageImpl implements AiAgentEvalFileStorage {

    private static final String AGENT_EVAL_TRANSCRIPTS_DIR = "agent_eval_transcripts";

    private final FileStorageService fileStorageService;

    @SuppressFBWarnings("EI")
    public AiAgentEvalFileStorageImpl(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @Override
    public void deleteTranscriptFile(FileEntry transcriptFile) {
        fileStorageService.deleteFile(AGENT_EVAL_TRANSCRIPTS_DIR, transcriptFile);
    }

    @Override
    public byte[] readTranscriptFile(FileEntry transcriptFile) {
        return fileStorageService.readFileToBytes(AGENT_EVAL_TRANSCRIPTS_DIR, transcriptFile);
    }

    @Override
    public FileEntry storeTranscriptFile(String filename, byte[] content) {
        return fileStorageService.storeFileContent(AGENT_EVAL_TRANSCRIPTS_DIR, filename, content);
    }
}
