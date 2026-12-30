/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The Azure calls the runner makes. A read returns {@code null} for what does not exist, and a delete ignores it.
 *
 * @author Ivica Cardic
 * @version ee
 */
interface AzureBatchOperations extends AutoCloseable {

    void putBlob(String container, String blob, Path file) throws IOException, InterruptedException;

    @Nullable
    InputStream getBlob(String container, String blob) throws IOException, InterruptedException;

    boolean blobExists(String container, String blob) throws IOException, InterruptedException;

    void deleteBlob(String container, String blob) throws IOException, InterruptedException;

    String signedBlobUrl(String container, String blob, Duration validity);

    /**
     * A URL that can add blobs to the container and overwrite them, and nothing else. Batch takes no narrower one.
     */
    String signedContainerUrl(String container, Duration validity);

    void createJob(Map<String, ?> job) throws IOException, InterruptedException;

    void createTask(String jobId, Map<String, ?> task) throws IOException, InterruptedException;

    /**
     * Ends the job, which counts against the account's quota, once its task has ended.
     */
    void endJobWithItsTask(String jobId) throws IOException, InterruptedException;

    List<BatchJob> listJobs(String jobIdPrefix) throws IOException, InterruptedException;

    @Nullable
    BatchTask getTask(String jobId, String taskId) throws IOException, InterruptedException;

    /**
     * A part of a file of the task, such as {@code stdout.txt}, from the offset on; empty when there is no more or no
     * file.
     */
    byte[] readTaskFile(String jobId, String taskId, String fileName, long offset)
        throws IOException, InterruptedException;

    void deleteJob(String jobId) throws IOException, InterruptedException;

    @Override
    void close();

    record BatchJob(String id, String creationTime, String state) {
    }

    record BatchTask(String state, @Nullable Integer exitCode, @Nullable String failure) {
    }
}
