/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.Task;
import com.google.api.services.compute.model.Instance;
import com.google.api.services.compute.model.Metadata;
import com.google.api.services.compute.model.Operation;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Execution;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Job;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Task;
import com.google.api.services.run.v2.model.GoogleLongrunningOperation;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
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
public class FakeGoogleCloudOperations implements GoogleCloudOperations {

    public final Map<String, Job> batchJobs = new LinkedHashMap<>();
    public final Deque<Job> batchJobSnapshots = new ArrayDeque<>();
    public final List<Task> batchTasks = new ArrayList<>();
    public final List<String> calls = new ArrayList<>();
    public final Map<String, GoogleCloudRunV2Execution> executions = new HashMap<>();
    public final Deque<GoogleCloudRunV2Execution> executionSnapshots = new ArrayDeque<>();
    public @Nullable IOException failCreate;
    public final Deque<IOException> pollFailures = new ArrayDeque<>();
    public final Map<String, Instance> instances = new LinkedHashMap<>();
    public final Deque<Operation> instanceOperations = new ArrayDeque<>();
    public final List<String> logFilters = new ArrayList<>();
    public final List<String> logLines = new ArrayList<>();
    public final Map<String, byte[]> objects = new HashMap<>();
    public final Deque<GoogleLongrunningOperation> operationSnapshots = new ArrayDeque<>();
    public final List<String> regions = new ArrayList<>();
    public final Map<String, GoogleCloudRunV2Job> runJobs = new LinkedHashMap<>();
    public final List<GoogleCloudRunV2Task> runTasks = new ArrayList<>();
    public GoogleLongrunningOperation runOperation = new GoogleLongrunningOperation();
    public final List<Duration> signedValidities = new ArrayList<>();
    private int openCount;

    public GoogleCloudOperationsFactory factory() {
        return (connectionSettings, region) -> {
            regions.add(region);

            openCount++;

            return this;
        };
    }

    @Override
    public void putObject(String bucket, String object, Path file) throws IOException {
        objects.put(bucket + "/" + object, Files.readAllBytes(file));
    }

    @Override
    public @Nullable InputStream getObject(String bucket, String object) {
        byte[] bytes = objects.get(bucket + "/" + object);

        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    @Override
    public boolean objectExists(String bucket, String object) {
        return objects.containsKey(bucket + "/" + object);
    }

    @Override
    public void deleteObject(String bucket, String object) {
        objects.remove(bucket + "/" + object);

        calls.add("deleteObject " + object);
    }

    @Override
    public String signUrl(String method, String bucket, String object, Duration validity) {
        signedValidities.add(validity);

        return "https://signed/" + method + "/" + bucket + "/" + object;
    }

    @Override
    public List<String> readLog(String projectId, String filter, int maxLines) {
        logFilters.add(filter);

        return logLines;
    }

    @Override
    public Job createBatchJob(String parent, String jobId, Job job) throws IOException {
        if (failCreate != null) {
            throw failCreate;
        }

        batchJobs.put(parent + "/jobs/" + jobId, job);

        return job;
    }

    @Override
    public @Nullable Job getBatchJob(String name) throws IOException {
        failPoll();

        return batchJobSnapshots.size() > 1 ? batchJobSnapshots.poll() : batchJobSnapshots.peek();
    }

    @Override
    public List<Job> listBatchJobs(String parent, String filter) {
        calls.add("listBatchJobs " + parent + " " + filter);

        return List.copyOf(batchJobs.values());
    }

    @Override
    public List<Task> listBatchTasks(String taskGroupName) {
        calls.add("listBatchTasks " + taskGroupName);

        return batchTasks;
    }

    @Override
    public void deleteBatchJob(String name) {
        calls.add("deleteBatchJob " + name);
    }

    @Override
    public GoogleLongrunningOperation createRunJob(String parent, String jobId, GoogleCloudRunV2Job job)
        throws IOException {

        if (failCreate != null) {
            throw failCreate;
        }

        runJobs.put(parent + "/jobs/" + jobId, job);

        return operationSnapshots.remove();
    }

    @Override
    public GoogleLongrunningOperation runJob(String name) {
        calls.add("runJob " + name);

        return runOperation;
    }

    @Override
    public GoogleLongrunningOperation getRunOperation(String name) {
        return operationSnapshots.remove();
    }

    @Override
    public @Nullable GoogleCloudRunV2Job getRunJob(String name) {
        return runJobs.get(name);
    }

    @Override
    public List<GoogleCloudRunV2Job> listRunJobs(String parent) {
        return List.copyOf(runJobs.values());
    }

    @Override
    public @Nullable GoogleCloudRunV2Execution getRunExecution(String name) throws IOException {
        failPoll();

        if (executionSnapshots.isEmpty()) {
            return executions.get(name);
        }

        return executionSnapshots.size() > 1 ? executionSnapshots.poll() : executionSnapshots.peek();
    }

    @Override
    public List<GoogleCloudRunV2Task> listRunTasks(String executionName) {
        return runTasks;
    }

    @Override
    public void cancelRunExecution(String name) {
        calls.add("cancelRunExecution " + name);
    }

    @Override
    public void deleteRunJob(String name) {
        calls.add("deleteRunJob " + name);
    }

    @Override
    public Operation insertInstance(String projectId, String zone, Instance instance) throws IOException {
        calls.add("insertInstance " + projectId + " " + zone + " " + instance.getName());

        if (failCreate != null) {
            throw failCreate;
        }

        instances.put(instance.getName(), instance);

        return done();
    }

    @Override
    public Operation getZoneOperation(String projectId, String zone, String name) {
        return instanceOperations.remove();
    }

    @Override
    public @Nullable Instance getInstance(String projectId, String zone, String name) {
        return instances.get(name);
    }

    @Override
    public List<Instance> listInstances(String projectId, String zone, String filter) {
        calls.add("listInstances " + filter);

        return List.copyOf(instances.values());
    }

    @Override
    public Operation setInstanceMetadata(String projectId, String zone, String name, Metadata metadata) {
        calls.add("setInstanceMetadata " + name);

        instances.get(name)
            .setMetadata(metadata);

        return done();
    }

    @Override
    public Operation startInstance(String projectId, String zone, String name) {
        calls.add("startInstance " + name);

        return done();
    }

    @Override
    public Operation resetInstance(String projectId, String zone, String name) {
        calls.add("resetInstance " + name);

        return done();
    }

    @Override
    public void stopInstance(String projectId, String zone, String name) {
        calls.add("stopInstance " + name);
    }

    @Override
    public void deleteInstance(String projectId, String zone, String name) {
        calls.add("deleteInstance " + name);

        instances.remove(name);
    }

    @Override
    public String readSerialPort(String projectId, String zone, String name) {
        return "the console of " + name;
    }

    private Operation done() {
        return instanceOperations.isEmpty() ? new Operation().setStatus("DONE") : instanceOperations.remove();
    }

    private void failPoll() throws IOException {
        IOException exception = pollFailures.poll();

        if (exception != null) {
            throw exception;
        }
    }

    public int openCount() {
        return openCount;
    }

    @Override
    public void close() {
        openCount--;
    }
}
