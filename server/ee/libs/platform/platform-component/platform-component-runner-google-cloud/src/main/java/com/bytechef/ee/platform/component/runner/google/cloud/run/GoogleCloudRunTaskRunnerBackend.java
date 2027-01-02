/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.run;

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
import com.google.api.services.run.v2.model.GoogleCloudRunV2Condition;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Execution;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ExecutionReference;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Job;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Task;
import com.google.api.services.run.v2.model.GoogleCloudRunV2TaskAttemptResult;
import com.google.api.services.run.v2.model.GoogleLongrunningOperation;
import com.google.api.services.run.v2.model.GoogleRpcStatus;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class GoogleCloudRunTaskRunnerBackend extends AbstractGoogleCloudTaskRunnerBackend {

    static final String JOB_ATTRIBUTE = "job";
    static final String TYPE = "google-cloud-run";

    private static final Duration MAX_COMPLETION_BUDGET = Duration.ofDays(7)
        .minus(Duration.ofMinutes(1));

    @Autowired
    public GoogleCloudRunTaskRunnerBackend() {
        this(GoogleCloudOperationsFactory.api(), Duration.ofSeconds(1));
    }

    GoogleCloudRunTaskRunnerBackend(GoogleCloudOperationsFactory operationsFactory, Duration minimumPollInterval) {
        super(operationsFactory, minimumPollInterval);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Google Cloud Run";
    }

    @Override
    public String getRemoteWorkingDirectory() {
        return GoogleCloudRunJobFactory.WORK_DIRECTORY;
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return GoogleCloudRunRunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        connectionSettings(context).validate();

        Duration completionBudget = context.completionBudget();

        if (completionBudget.compareTo(MAX_COMPLETION_BUDGET) > 0) {
            throw new IllegalArgumentException(
                "The google-cloud-run runner cannot run a job for %s: Cloud Run stops a job after 7 days".formatted(
                    completionBudget));
        }

        GoogleCloudRunRunnerSettings.of(request.languageId(), request.runnerParameters());
        GoogleCloudParameters.completionCheckInterval(TYPE, request.runnerParameters());
    }

    @Override
    public Optional<RemoteJobHandle> find(RemoteJobKey key, RemoteJobContext context) {
        String bucket = GoogleCloudParameters.bucket(TYPE, context.runnerParameters());
        String jobNamePrefix = parent(context) + "/jobs/" + GoogleCloudJobNames.jobNamePrefix(key);

        try (GoogleCloudOperations operations = operations(context)) {
            List<GoogleCloudRunV2Job> jobs = operations.listRunJobs(parent(context))
                .stream()
                .filter(job -> job.getName() != null && job.getName()
                    .startsWith(jobNamePrefix))
                .sorted(
                    Comparator
                        .comparing(
                            GoogleCloudRunV2Job::getCreateTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .reversed())
                .toList();

            RemoteJobHandle completed = null;

            for (GoogleCloudRunV2Job job : jobs) {
                GoogleCloudRunV2ExecutionReference executionReference = job.getLatestCreatedExecution();

                if (executionReference == null || executionReference.getName() == null) {
                    continue;
                }

                String executionName = executionName(job.getName(), executionReference.getName());

                GoogleCloudRunV2Execution execution = operations.getRunExecution(executionName);

                if (execution == null) {
                    continue;
                }

                RemoteJobHandle handle = handle(job.getName(), executionName, bucket);

                if (execution.getCompletionTime() == null) {
                    return Optional.of(handle);
                }

                if (completed == null && operations.objectExists(
                    bucket, attribute(handle, PREFIX_ATTRIBUTE) + GoogleCloudJobNames.OUTPUT_OBJECT)) {

                    completed = handle;
                }
            }

            return Optional.ofNullable(completed);
        } catch (IOException exception) {
            throw findFailure(exception);
        }
    }

    @Override
    public RemoteJobHandle submit(
        RemoteJobSpec spec, InputStream inputArchive, Deadline runningDeadline, RemoteJobContext context)
        throws InterruptedException {

        GoogleCloudRunRunnerSettings settings = GoogleCloudRunRunnerSettings.of(
            spec.languageId(), spec.runnerParameters());

        String parent = parent(context);
        String jobId = GoogleCloudJobNames.newJobName(spec.key());

        String jobName = parent + "/jobs/" + jobId;
        String prefix = GoogleCloudJobNames.stagingPrefix(jobId);

        boolean submitted = false;

        try (GoogleCloudOperations operations = operations(context)) {
            try {
                stageInput(operations, inputArchive, settings.bucket(), prefix);

                GoogleLongrunningOperation createOperation = operations.createRunJob(
                    parent, jobId,
                    GoogleCloudRunJobFactory.job(
                        spec, settings, GoogleCloudJobNames.labels(spec.key()), prefix, context.completionBudget()));

                awaitOperation(operations, createOperation, runningDeadline, context);

                String executionName = startedExecution(operations, jobName, operations.runJob(jobName));

                submitted = true;

                return handle(jobName, executionName, settings.bucket());
            } finally {
                if (!submitted) {
                    discard(operations, null, jobName, settings.bucket(), prefix);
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
        String logFilter = logFilter(handle);

        RemoteCallRetry remoteCallRetry = new RemoteCallRetry(
            pollInterval, completionDeadline, GoogleCloudErrors::isTransient);

        try (GoogleCloudOperations operations = operations(context)) {
            boolean started = false;

            while (true) {
                GoogleCloudRunV2Execution execution = remoteCallRetry.call(
                    () -> operations.getRunExecution(handle.id()));

                if (execution == null) {
                    throw new IllegalStateException(
                        "The google-cloud-run execution %s disappeared".formatted(handle.id()));
                }

                if (execution.getCompletionTime() != null) {
                    if (count(execution.getCancelledCount()) > 0) {
                        return new RemoteJobExit(true, null, "the execution was cancelled");
                    }

                    Integer exitCode = count(execution.getSucceededCount()) > 0
                        ? Integer.valueOf(0) : exitCode(operations, handle);

                    return exit(operations, handle, exitCode, reason(execution), logFilter, logSink, context);
                }

                // Between the end of the code and that of the execution nothing runs any more.
                started = started || count(execution.getRunningCount()) > 0 ||
                    count(execution.getSucceededCount()) > 0 || count(execution.getFailedCount()) > 0;

                if (!started && runningDeadline.isExpired()) {
                    throw new IllegalStateException(
                        "The google-cloud-run job did not start within %s: %s".formatted(
                            runningDeadline.getBudget(), reason(execution)));
                }

                if (completionDeadline.isExpired()) {
                    return timedOut(operations, logFilter, logSink, context);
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

        String executionName = cleanupMode == CleanupMode.KILL_AND_DELETE ? handle.id() : null;

        uninterrupted(() -> {
            try (GoogleCloudOperations operations = operations(context)) {
                discard(
                    operations, executionName, attribute(handle, JOB_ATTRIBUTE), attribute(handle, BUCKET_ATTRIBUTE),
                    attribute(handle, PREFIX_ATTRIBUTE));
            }
        });
    }

    private void awaitOperation(
        GoogleCloudOperations operations, GoogleLongrunningOperation operation, Deadline deadline,
        RemoteJobContext context) throws IOException, InterruptedException {

        GoogleLongrunningOperation currentOperation = operation;

        while (!Boolean.TRUE.equals(currentOperation.getDone())) {
            deadline.check(TYPE, "creating the job");

            Thread.sleep(pollInterval(context.runnerParameters()).toMillis());

            currentOperation = operations.getRunOperation(currentOperation.getName());
        }

        GoogleRpcStatus error = currentOperation.getError();

        if (error != null) {
            throw new IllegalStateException(
                "The google-cloud-run runner failed while creating the job: " + error.getMessage());
        }
    }

    private void discard(
        GoogleCloudOperations operations, @Nullable String executionName, String jobName, String bucket,
        String prefix) {

        uninterrupted(() -> {
            if (executionName != null) {
                quietly("cancel the execution", () -> operations.cancelRunExecution(executionName));
            }

            quietly("delete the job", () -> operations.deleteRunJob(jobName));

            deleteStagedObjects(operations, bucket, prefix);
        });
    }

    private String parent(RemoteJobContext context) {
        return "projects/%s/locations/%s".formatted(
            connectionSettings(context).projectId(), GoogleCloudParameters.region(TYPE, context.runnerParameters()));
    }

    private static int count(@Nullable Integer count) {
        return count == null ? 0 : count;
    }

    /**
     * A job names its latest execution without the job's own path.
     */
    private static String executionName(String jobName, String name) {
        return name.contains("/") ? name : jobName + "/executions/" + name;
    }

    @Nullable
    private static Integer exitCode(GoogleCloudOperations operations, RemoteJobHandle handle) throws IOException {
        for (GoogleCloudRunV2Task task : operations.listRunTasks(handle.id())) {
            GoogleCloudRunV2TaskAttemptResult taskAttemptResult = task.getLastAttemptResult();

            if (taskAttemptResult != null && taskAttemptResult.getExitCode() != null) {
                return taskAttemptResult.getExitCode();
            }
        }

        return null;
    }

    private static RemoteJobHandle handle(String jobName, String executionName, String bucket) {
        return new RemoteJobHandle(
            executionName,
            Map.of(
                BUCKET_ATTRIBUTE, bucket, JOB_ATTRIBUTE, jobName, PREFIX_ATTRIBUTE,
                GoogleCloudJobNames.stagingPrefix(lastSegment(jobName))));
    }

    private static String lastSegment(String name) {
        return name.substring(name.lastIndexOf('/') + 1);
    }

    private String logFilter(RemoteJobHandle handle) {
        return ("resource.type=\"cloud_run_job\" AND resource.labels.job_name=\"%s\" AND " +
            "labels.\"run.googleapis.com/execution_name\"=\"%s\"").formatted(
                lastSegment(attribute(handle, JOB_ATTRIBUTE)), lastSegment(handle.id()));
    }

    private static String reason(GoogleCloudRunV2Execution execution) {
        List<GoogleCloudRunV2Condition> conditions = execution.getConditions();

        String messages = conditions == null ? "" : conditions.stream()
            .map(GoogleCloudRunV2Condition::getMessage)
            .filter(message -> message != null && !message.isBlank())
            .distinct()
            .collect(Collectors.joining("; "));

        return text(messages, "Cloud Run gave no reason");
    }

    private static String startedExecution(
        GoogleCloudOperations operations, String jobName, GoogleLongrunningOperation runOperation)
        throws IOException {

        Map<String, Object> metadata = runOperation.getMetadata();

        Object name = metadata == null ? null : metadata.get("name");

        if (name != null) {
            return executionName(jobName, name.toString());
        }

        return Stream.ofNullable(operations.getRunJob(jobName))
            .map(GoogleCloudRunV2Job::getLatestCreatedExecution)
            .filter(executionReference -> executionReference != null && executionReference.getName() != null)
            .map(executionReference -> executionName(jobName, executionReference.getName()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                "The google-cloud-run runner failed while submitting the job: Cloud Run named no execution"));
    }
}
