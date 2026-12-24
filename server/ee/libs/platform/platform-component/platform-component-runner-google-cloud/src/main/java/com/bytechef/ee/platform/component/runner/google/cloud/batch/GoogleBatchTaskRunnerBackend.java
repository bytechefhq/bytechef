/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.batch;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.ee.platform.component.runner.google.cloud.AbstractGoogleCloudTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudErrors;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperationsFactory;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudParameters;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.JobStatus;
import com.google.api.services.batch.v1.model.StatusEvent;
import com.google.api.services.batch.v1.model.Task;
import com.google.api.services.batch.v1.model.TaskExecution;
import com.google.api.services.batch.v1.model.TaskStatus;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class GoogleBatchTaskRunnerBackend extends AbstractGoogleCloudTaskRunnerBackend {

    static final String TYPE = "google-batch";

    private static final Set<String> CANCELLED =
        Set.of("CANCELLED", "CANCELLATION_IN_PROGRESS", "DELETION_IN_PROGRESS");
    private static final Duration MAX_COMPLETION_BUDGET = Duration.ofDays(7)
        .minus(Duration.ofMinutes(10));
    private static final int MAX_EXIT_CODE = 255;
    private static final Set<String> NOT_STARTED = Set.of("STATE_UNSPECIFIED", "QUEUED", "SCHEDULED");
    private static final Duration URL_MARGIN = Duration.ofMinutes(10);

    @Autowired
    public GoogleBatchTaskRunnerBackend() {
        this(GoogleCloudOperationsFactory.api(), Duration.ofSeconds(1));
    }

    GoogleBatchTaskRunnerBackend(GoogleCloudOperationsFactory operationsFactory, Duration minimumPollInterval) {
        super(operationsFactory, minimumPollInterval);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Google Batch";
    }

    @Override
    public String getRemoteWorkingDirectory() {
        return GoogleBatchJobFactory.WORK_DIRECTORY;
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return GoogleBatchRunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        connectionSettings(context).validate();

        Duration completionBudget = context.completionBudget();

        if (completionBudget.compareTo(MAX_COMPLETION_BUDGET) > 0) {
            throw new IllegalArgumentException(
                ("The google-batch runner cannot run a job for %s: its signed URLs must outlive the job by 10 " +
                    "minutes, and a signed URL lasts at most 7 days").formatted(completionBudget));
        }

        GoogleBatchRunnerSettings.of(request.languageId(), request.runnerParameters());
        GoogleCloudParameters.completionCheckInterval(TYPE, request.runnerParameters());
    }

    @Override
    public Optional<RemoteJobHandle> find(RemoteJobKey key, RemoteJobContext context) {
        String bucket = GoogleCloudParameters.bucket(TYPE, context.runnerParameters());
        String keyHash = GoogleCloudJobNames.keyHash(key);

        try (GoogleCloudOperations operations = operations(context)) {
            List<Job> jobs = operations
                .listBatchJobs(parent(context), "labels." + GoogleCloudJobNames.LABEL_KEY + "=" + keyHash)
                .stream()
                .filter(job -> hasLabel(job, keyHash))
                .sorted(Comparator.comparing(Job::getCreateTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .reversed())
                .toList();

            for (Job job : jobs) {
                if (!isTerminal(state(job))) {
                    return Optional.of(handle(job.getName(), bucket));
                }
            }

            for (Job job : jobs) {
                RemoteJobHandle handle = handle(job.getName(), bucket);

                if (operations.objectExists(
                    bucket, attribute(handle, PREFIX_ATTRIBUTE) + GoogleCloudJobNames.OUTPUT_OBJECT)) {

                    return Optional.of(handle);
                }
            }

            return Optional.empty();
        } catch (IOException exception) {
            throw findFailure(exception);
        }
    }

    @Override
    public RemoteJobHandle submit(
        RemoteJobSpec spec, InputStream inputArchive, Deadline runningDeadline, RemoteJobContext context)
        throws InterruptedException {

        GoogleBatchRunnerSettings settings = GoogleBatchRunnerSettings.of(spec.languageId(), spec.runnerParameters());

        String parent = parent(context);
        String jobId = GoogleCloudJobNames.newJobName(spec.key());

        RemoteJobHandle handle = handle(parent + "/jobs/" + jobId, settings.bucket());

        String prefix = attribute(handle, PREFIX_ATTRIBUTE);

        boolean submitted = false;

        try (GoogleCloudOperations operations = operations(context)) {
            try {
                stageInput(operations, inputArchive, settings.bucket(), prefix);

                Duration urlValidity = context.completionBudget()
                    .plus(URL_MARGIN);

                Job job = GoogleBatchJobFactory.job(
                    spec, settings, GoogleCloudJobNames.labels(spec.key()),
                    operations.signUrl(
                        "GET", settings.bucket(), prefix + GoogleCloudJobNames.INPUT_OBJECT, urlValidity),
                    operations.signUrl(
                        "PUT", settings.bucket(), prefix + GoogleCloudJobNames.OUTPUT_OBJECT, urlValidity),
                    context.completionBudget());

                operations.createBatchJob(parent, jobId, job);

                submitted = true;

                return handle;
            } finally {
                if (!submitted) {
                    discard(operations, handle);
                }
            }
        } catch (IOException exception) {
            throw failure("submitting the job", exception);
        }
    }

    @Override
    public RemoteJobExit await(
        RemoteJobHandle handle, Deadline runningDeadline, Deadline completionDeadline, RemoteLogSink logSink,
        RemoteJobContext context) throws InterruptedException {

        Duration pollInterval = pollInterval(context.runnerParameters());

        RemoteCallRetry remoteCallRetry = new RemoteCallRetry(
            pollInterval, completionDeadline, GoogleCloudErrors::isTransient);

        try (GoogleCloudOperations operations = operations(context)) {
            while (true) {
                Job job = remoteCallRetry.call(() -> operations.getBatchJob(handle.id()));

                if (job == null) {
                    throw new IllegalStateException("The google-batch job %s disappeared".formatted(handle.id()));
                }

                String state = state(job);

                if (CANCELLED.contains(state)) {
                    return new RemoteJobExit(true, null, "the job was cancelled");
                }

                if (isTerminal(state)) {
                    Integer exitCode = "SUCCEEDED".equals(state) ? Integer.valueOf(0) : exitCode(operations, handle);

                    return exit(
                        operations, handle, exitCode, lastEvent(job, state), logFilter(job, context), logSink,
                        context);
                }

                if (NOT_STARTED.contains(state) && runningDeadline.isExpired()) {
                    throw new IllegalStateException(
                        "The google-batch job did not start within %s; the region may have no capacity: %s".formatted(
                            runningDeadline.getBudget(), lastEvent(job, state)));
                }

                if (completionDeadline.isExpired()) {
                    return timedOut(operations, logFilter(job, context), logSink, context);
                }

                Thread.sleep(pollInterval.toMillis());
            }
        } catch (IOException exception) {
            throw failure("waiting for the job", exception);
        }
    }

    @Override
    public void cleanup(RemoteJobHandle handle, CleanupMode cleanupMode, RemoteJobContext context) {
        if (cleanupMode == CleanupMode.DETACH) {
            return;
        }

        uninterrupted(() -> {
            try (GoogleCloudOperations operations = operations(context)) {
                discard(operations, handle);
            }
        });
    }

    /**
     * Deleting a job that is still running stops it.
     */
    private void discard(GoogleCloudOperations operations, RemoteJobHandle handle) {
        uninterrupted(() -> {
            quietly("delete the job", () -> operations.deleteBatchJob(handle.id()));

            Map<String, String> attributes = handle.attributes();

            deleteStagedObjects(operations, attributes.get(BUCKET_ATTRIBUTE), attributes.get(PREFIX_ATTRIBUTE));
        });
    }

    private String parent(RemoteJobContext context) {
        return "projects/%s/locations/%s".formatted(
            connectionSettings(context).projectId(), GoogleCloudParameters.region(TYPE, context.runnerParameters()));
    }

    private String logFilter(Job job, RemoteJobContext context) {
        return "logName=\"projects/%s/logs/batch_task_logs\" AND labels.job_uid=\"%s\"".formatted(
            connectionSettings(context).projectId(), job.getUid());
    }

    /**
     * Batch reports the exit code of the first container that failed, and codes from 50000 up for failures of its own.
     */
    @Nullable
    private static Integer exitCode(GoogleCloudOperations operations, RemoteJobHandle handle) throws IOException {
        for (Task task : operations.listBatchTasks(handle.id() + "/taskGroups/group0")) {
            TaskStatus taskStatus = task.getStatus();

            if (taskStatus == null || taskStatus.getStatusEvents() == null) {
                continue;
            }

            for (StatusEvent statusEvent : taskStatus.getStatusEvents()) {
                TaskExecution taskExecution = statusEvent.getTaskExecution();

                if (taskExecution == null || taskExecution.getExitCode() == null) {
                    continue;
                }

                int exitCode = taskExecution.getExitCode();

                if (exitCode > 0 && exitCode <= MAX_EXIT_CODE) {
                    return exitCode;
                }
            }
        }

        return null;
    }

    private static RemoteJobHandle handle(String jobName, String bucket) {
        String jobId = jobName.substring(jobName.lastIndexOf('/') + 1);

        return new RemoteJobHandle(
            jobName, Map.of(BUCKET_ATTRIBUTE, bucket, PREFIX_ATTRIBUTE, GoogleCloudJobNames.stagingPrefix(jobId)));
    }

    private static boolean hasLabel(Job job, String keyHash) {
        Map<String, String> labels = job.getLabels();

        return labels != null && Objects.equals(labels.get(GoogleCloudJobNames.LABEL_KEY), keyHash);
    }

    private static boolean isTerminal(String state) {
        return "SUCCEEDED".equals(state) || "FAILED".equals(state) || CANCELLED.contains(state);
    }

    private static String lastEvent(Job job, String state) {
        JobStatus jobStatus = job.getStatus();

        if (jobStatus == null || jobStatus.getStatusEvents() == null) {
            return state;
        }

        return jobStatus.getStatusEvents()
            .stream()
            .max(Comparator.comparing(StatusEvent::getEventTime, Comparator.nullsFirst(Comparator.naturalOrder())))
            .map(StatusEvent::getDescription)
            .filter(description -> !description.isBlank())
            .orElse(state);
    }

    private static String state(Job job) {
        JobStatus jobStatus = job.getStatus();

        return jobStatus == null ? "STATE_UNSPECIFIED" : text(jobStatus.getState(), "STATE_UNSPECIFIED");
    }
}
