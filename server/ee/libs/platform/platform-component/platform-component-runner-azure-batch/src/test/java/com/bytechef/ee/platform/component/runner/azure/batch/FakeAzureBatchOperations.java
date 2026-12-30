/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
class FakeAzureBatchOperations implements AzureBatchOperations {

    final Map<String, byte[]> blobs = new HashMap<>();
    final List<String> calls = new ArrayList<>();
    @Nullable
    IOException failCreateTask;
    final Map<String, String> files = new HashMap<>();
    final List<BatchJob> jobs = new ArrayList<>();
    final Map<String, Map<String, ?>> createdJobs = new LinkedHashMap<>();
    final Map<String, Map<String, ?>> createdTasks = new LinkedHashMap<>();
    int openCount;
    final Deque<IOException> pollFailures = new ArrayDeque<>();
    final Map<String, BatchTask> tasks = new HashMap<>();
    final Deque<BatchTask> taskSnapshots = new ArrayDeque<>();
    final List<Duration> validities = new ArrayList<>();

    AzureBatchOperationsFactory factory() {
        return connectionSettings -> {
            openCount++;

            return this;
        };
    }

    @Override
    public void putBlob(String container, String blob, Path file) throws IOException {
        blobs.put(container + "/" + blob, Files.readAllBytes(file));
    }

    @Override
    public @Nullable InputStream getBlob(String container, String blob) {
        byte[] bytes = blobs.get(container + "/" + blob);

        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    @Override
    public boolean blobExists(String container, String blob) {
        return blobs.containsKey(container + "/" + blob);
    }

    @Override
    public void deleteBlob(String container, String blob) {
        blobs.remove(container + "/" + blob);

        calls.add("deleteBlob " + blob);
    }

    @Override
    public String signedBlobUrl(String container, String blob, Duration validity) {
        validities.add(validity);

        return "https://signed/" + container + "/" + blob;
    }

    @Override
    public String signedContainerUrl(String container, Duration validity) {
        validities.add(validity);

        return "https://signed/" + container;
    }

    @Override
    public void createJob(Map<String, ?> job) {
        createdJobs.put((String) job.get("id"), job);
    }

    @Override
    public void createTask(String jobId, Map<String, ?> task) throws IOException {
        if (failCreateTask != null) {
            throw failCreateTask;
        }

        createdTasks.put(jobId, task);
    }

    @Override
    public void endJobWithItsTask(String jobId) {
        calls.add("endJobWithItsTask " + jobId);
    }

    @Override
    public List<BatchJob> listJobs(String jobIdPrefix) {
        return jobs;
    }

    @Override
    public @Nullable BatchTask getTask(String jobId, String taskId) throws IOException {
        IOException exception = pollFailures.poll();

        if (exception != null) {
            throw exception;
        }

        if (taskSnapshots.isEmpty()) {
            return tasks.get(jobId);
        }

        return taskSnapshots.size() > 1 ? taskSnapshots.poll() : taskSnapshots.peek();
    }

    @Override
    public byte[] readTaskFile(String jobId, String taskId, String fileName, long offset) {
        byte[] bytes = files.getOrDefault(fileName, "")
            .getBytes(StandardCharsets.UTF_8);

        // Hands out a few bytes at a time, so that the parts have to be put together.
        return offset >= bytes.length
            ? new byte[0] : Arrays.copyOfRange(bytes, (int) offset, (int) Math.min(bytes.length, offset + 4));
    }

    @Override
    public void deleteJob(String jobId) {
        calls.add("deleteJob " + jobId);
    }

    @Override
    public void close() {
        openCount--;
    }
}
