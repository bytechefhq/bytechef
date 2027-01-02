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
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The Google Cloud calls the runners make. A name is the full resource name, such as
 * {@code projects/p/locations/europe-west1/jobs/j}; a parent is the part before {@code /jobs}. A read returns
 * {@code null} for what does not exist, and a delete ignores it.
 *
 * @author Ivica Cardic
 * @version ee
 */
public interface GoogleCloudOperations extends AutoCloseable {

    void putObject(String bucket, String object, Path file) throws IOException;

    @Nullable
    InputStream getObject(String bucket, String object) throws IOException;

    boolean objectExists(String bucket, String object) throws IOException;

    void deleteObject(String bucket, String object) throws IOException;

    String signUrl(String method, String bucket, String object, Duration validity);

    /**
     * The last lines the filter matches, oldest first.
     */
    List<String> readLog(String projectId, String filter, int maxLines) throws IOException;

    Job createBatchJob(String parent, String jobId, Job job) throws IOException;

    @Nullable
    Job getBatchJob(String name) throws IOException;

    List<Job> listBatchJobs(String parent, String filter) throws IOException;

    List<Task> listBatchTasks(String taskGroupName) throws IOException;

    void deleteBatchJob(String name) throws IOException;

    GoogleLongrunningOperation createRunJob(String parent, String jobId, GoogleCloudRunV2Job job) throws IOException;

    GoogleLongrunningOperation runJob(String name) throws IOException;

    GoogleLongrunningOperation getRunOperation(String name) throws IOException;

    @Nullable
    GoogleCloudRunV2Job getRunJob(String name) throws IOException;

    List<GoogleCloudRunV2Job> listRunJobs(String parent) throws IOException;

    @Nullable
    GoogleCloudRunV2Execution getRunExecution(String name) throws IOException;

    List<GoogleCloudRunV2Task> listRunTasks(String executionName) throws IOException;

    void cancelRunExecution(String name) throws IOException;

    void deleteRunJob(String name) throws IOException;

    Operation insertInstance(String projectId, String zone, Instance instance) throws IOException;

    Operation getZoneOperation(String projectId, String zone, String name) throws IOException;

    @Nullable
    Instance getInstance(String projectId, String zone, String name) throws IOException;

    List<Instance> listInstances(String projectId, String zone, String filter) throws IOException;

    Operation setInstanceMetadata(String projectId, String zone, String name, Metadata metadata) throws IOException;

    Operation startInstance(String projectId, String zone, String name) throws IOException;

    /**
     * Restarts a running instance at once, as if by its reset button.
     */
    Operation resetInstance(String projectId, String zone, String name) throws IOException;

    void stopInstance(String projectId, String zone, String name) throws IOException;

    void deleteInstance(String projectId, String zone, String name) throws IOException;

    /**
     * What an instance wrote to its first serial port, or an empty text when it does not exist.
     */
    String readSerialPort(String projectId, String zone, String name) throws IOException;

    @Override
    void close();
}
