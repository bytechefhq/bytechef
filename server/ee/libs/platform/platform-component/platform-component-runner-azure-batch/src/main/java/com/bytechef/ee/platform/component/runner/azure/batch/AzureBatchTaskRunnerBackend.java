/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureBatchOperations.BatchJob;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureBatchOperations.BatchTask;
import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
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
import com.bytechef.platform.component.runner.remote.RemoteTaskRunnerBackend;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class AzureBatchTaskRunnerBackend implements RemoteTaskRunnerBackend {

    static final String CONTAINER_ATTRIBUTE = "container";
    static final String TYPE = "azure-batch";

    private static final Logger log = LoggerFactory.getLogger(AzureBatchTaskRunnerBackend.class);

    private static final String COMPLETED = "completed";
    private static final int MAX_LOG_PARTS_PER_POLL = 10;
    private static final int MAX_LOG_PARTS_TERMINAL = 1_000;
    private static final Duration URL_MARGIN = Duration.ofMinutes(10);

    private final Duration minimumPollInterval;
    private final AzureBatchOperationsFactory operationsFactory;

    @Autowired
    public AzureBatchTaskRunnerBackend() {
        this(RestAzureBatchOperations::new, Duration.ofSeconds(1));
    }

    AzureBatchTaskRunnerBackend(AzureBatchOperationsFactory operationsFactory, Duration minimumPollInterval) {
        this.operationsFactory = operationsFactory;
        this.minimumPollInterval = minimumPollInterval;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Azure Batch";
    }

    @Override
    public String getRemoteWorkingDirectory() {
        return AzureBatchJobFactory.WORK_DIRECTORY;
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return AzureBatchRunnerSettings.properties();
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("azure", 1));
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        connectionSettings(context).validateBatch();

        AzureBatchRunnerSettings.of(request.languageId(), request.runnerParameters());
        AzureBatchRunnerSettings.completionCheckInterval(request.runnerParameters());
    }

    @Override
    public Optional<RemoteJobHandle> find(RemoteJobKey key, RemoteJobContext context) {
        String container = AzureBatchRunnerSettings.container(context.runnerParameters());

        try (AzureBatchOperations operations = operations(context)) {
            List<BatchJob> jobs = operations.listJobs(AzureBatchJobNames.jobIdPrefix(key))
                .stream()
                .filter(job -> !"deleting".equalsIgnoreCase(job.state()))
                .sorted(Comparator.comparing(BatchJob::creationTime)
                    .reversed())
                .toList();

            String completedJobId = null;

            for (BatchJob job : jobs) {
                BatchTask task = operations.getTask(job.id(), AzureBatchJobFactory.TASK_ID);

                if (task == null) {
                    continue;
                }

                if (!COMPLETED.equals(task.state())) {
                    return Optional.of(handle(job.id(), container));
                }

                if (completedJobId == null && hasOutput(operations, job.id(), container)) {
                    completedJobId = job.id();
                }
            }

            return completedJobId == null ? Optional.empty() : Optional.of(handle(completedJobId, container));
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(
                "Interrupted while the azure-batch runner was looking for a job to resume", exception);
        } catch (IOException exception) {
            throw failure("looking for a job to resume", exception);
        }
    }

    @Override
    public RemoteJobHandle submit(
        RemoteJobSpec spec, InputStream inputArchive, Deadline runningDeadline, RemoteJobContext context)
        throws InterruptedException {

        AzureBatchRunnerSettings settings = AzureBatchRunnerSettings.of(spec.languageId(), spec.runnerParameters());

        String container = settings.container();
        String jobId = AzureBatchJobNames.newJobId(spec.key());

        String prefix = AzureBatchJobNames.stagingPrefix(jobId);

        Duration completionBudget = context.completionBudget();

        Duration urlValidity = completionBudget.plus(URL_MARGIN);

        boolean submitted = false;

        try (AzureBatchOperations operations = operations(context)) {
            try {
                stage(operations, inputArchive, container, prefix + AzureBatchJobNames.INPUT_BLOB);
                stage(
                    operations, new ByteArrayInputStream(
                        AzureBatchJobFactory.script(spec)
                            .getBytes(StandardCharsets.UTF_8)),
                    container, prefix + AzureBatchJobNames.SCRIPT_BLOB);

                operations.createJob(AzureBatchJobFactory.job(jobId, spec.key(), settings));
                operations.createTask(
                    jobId,
                    AzureBatchJobFactory.task(
                        spec, settings, prefix,
                        operations.signedBlobUrl(container, prefix + AzureBatchJobNames.INPUT_BLOB, urlValidity),
                        operations.signedBlobUrl(container, prefix + AzureBatchJobNames.SCRIPT_BLOB, urlValidity),
                        operations.signedContainerUrl(container, urlValidity), completionBudget));

                submitted = true;
            } finally {
                if (!submitted) {
                    discard(operations, jobId, container);
                }
            }

            quietly("end the job with its task", () -> operations.endJobWithItsTask(jobId));

            return handle(jobId, container);
        } catch (IOException exception) {
            throw failure("submitting the job", exception);
        }
    }

    @Override
    public RemoteJobExit await(
        RemoteJobHandle handle, Deadline runningDeadline, Deadline completionDeadline, RemoteLogSink logSink,
        RemoteJobContext context) throws InterruptedException {

        Duration pollInterval = pollInterval(context.runnerParameters());
        String jobId = handle.id();

        RemoteCallRetry remoteCallRetry = new RemoteCallRetry(
            pollInterval, completionDeadline, AzureHttpClient::isTransient);

        TaskFile stdout = new TaskFile(jobId, "stdout.txt", logSink::appendStdout);
        TaskFile stderr = new TaskFile(jobId, "stderr.txt", logSink::appendStderr);

        try (AzureBatchOperations operations = operations(context)) {
            while (true) {
                BatchTask task = remoteCallRetry.call(
                    () -> operations.getTask(jobId, AzureBatchJobFactory.TASK_ID));

                if (task == null) {
                    throw new IllegalStateException("The azure-batch job %s disappeared".formatted(jobId));
                }

                boolean completed = COMPLETED.equals(task.state());

                if (completed || "running".equals(task.state())) {
                    int maxParts = completed ? MAX_LOG_PARTS_TERMINAL : MAX_LOG_PARTS_PER_POLL;

                    stdout.drain(operations, maxParts);
                    stderr.drain(operations, maxParts);

                    if (completed) {
                        return exit(operations, handle, task);
                    }
                } else if (runningDeadline.isExpired()) {
                    throw new IllegalStateException(
                        "The azure-batch job did not start within %s; the pool may have no free node".formatted(
                            runningDeadline.getBudget()));
                }

                if (completionDeadline.isExpired()) {
                    return RemoteJobExit.timedOut();
                }

                Thread.sleep(pollInterval.toMillis());
            }
        } catch (IOException exception) {
            throw failure("waiting for the job", exception);
        }
    }

    @Override
    public @Nullable InputStream collect(RemoteJobHandle handle, Deadline completionDeadline, RemoteJobContext context)
        throws InterruptedException {

        AzureBatchOperations operations = operations(context);

        boolean handedOver = false;

        try {
            InputStream inputStream = operations.getBlob(
                container(handle), AzureBatchJobNames.stagingPrefix(handle.id()) + AzureBatchJobNames.OUTPUT_BLOB);

            if (inputStream == null) {
                return null;
            }

            handedOver = true;

            return new FilterInputStream(inputStream) {

                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        operations.close();
                    }
                }
            };
        } catch (IOException exception) {
            throw failure("collecting the outputs", exception);
        } finally {
            if (!handedOver) {
                operations.close();
            }
        }
    }

    @Override
    public void cleanup(RemoteJobHandle handle, CleanupMode cleanupMode, RemoteJobContext context) {
        if (cleanupMode == CleanupMode.DETACH) {
            return;
        }

        try (AzureBatchOperations operations = operations(context)) {
            discard(operations, handle.id(), container(handle));
        }
    }

    private Duration pollInterval(Parameters runnerParameters) {
        Duration interval = AzureBatchRunnerSettings.completionCheckInterval(runnerParameters);

        return interval.compareTo(minimumPollInterval) < 0 ? minimumPollInterval : interval;
    }

    private AzureBatchOperations operations(RemoteJobContext context) {
        return operationsFactory.create(connectionSettings(context));
    }

    private static AzureConnectionSettings connectionSettings(RemoteJobContext context) {
        ComponentConnection connection = context.connection();

        if (connection == null) {
            throw new IllegalArgumentException(
                "The Azure Batch runner needs a connection; select one in the task's connections");
        }

        return AzureConnectionSettings.of(connection);
    }

    private static String container(RemoteJobHandle handle) {
        String container = handle.attributes()
            .get(CONTAINER_ATTRIBUTE);

        if (container == null) {
            throw new IllegalStateException("The azure-batch job handle %s has no container".formatted(handle.id()));
        }

        return container;
    }

    /**
     * Deleting a job that is still running stops its task. An interrupt pending on this thread must not cut this short.
     */
    private static void discard(AzureBatchOperations operations, String jobId, String container) {
        boolean interrupted = Thread.interrupted();

        try {
            String prefix = AzureBatchJobNames.stagingPrefix(jobId);

            quietly("delete the job", () -> operations.deleteJob(jobId));

            for (String blob : List.of(
                AzureBatchJobNames.INPUT_BLOB, AzureBatchJobNames.SCRIPT_BLOB, AzureBatchJobNames.OUTPUT_BLOB)) {

                quietly("delete the staged " + blob, () -> operations.deleteBlob(container, prefix + blob));
            }
        } finally {
            if (interrupted) {
                Thread.currentThread()
                    .interrupt();
            }
        }
    }

    /**
     * The output archive is written whatever the code's own exit code was, so without one the exit code belongs to a
     * failed transfer or to a task that was killed, and not to the code.
     */
    private static RemoteJobExit exit(AzureBatchOperations operations, RemoteJobHandle handle, BatchTask task)
        throws IOException, InterruptedException {

        Integer exitCode = task.exitCode();

        if (exitCode != null && hasOutput(operations, handle.id(), container(handle))) {
            return RemoteJobExit.of(exitCode);
        }

        String failure = task.failure();

        if (failure == null) {
            failure = exitCode == null ? "Azure Batch gave no reason" : "the task ended with exit code " + exitCode;
        }

        return new RemoteJobExit(true, null, "it left no output: " + failure);
    }

    private static IllegalStateException failure(String phase, IOException exception) {
        String reason = exception instanceof AzureServiceException ? exception.getMessage() : "no response from Azure";

        return new IllegalStateException(
            "The azure-batch runner failed while %s: %s".formatted(phase, reason), exception);
    }

    private static RemoteJobHandle handle(String jobId, String container) {
        return new RemoteJobHandle(jobId, Map.of(CONTAINER_ATTRIBUTE, container));
    }

    private static boolean hasOutput(AzureBatchOperations operations, String jobId, String container)
        throws IOException, InterruptedException {

        return operations.blobExists(
            container, AzureBatchJobNames.stagingPrefix(jobId) + AzureBatchJobNames.OUTPUT_BLOB);
    }

    private static void quietly(String action, AzureRunnable azureRunnable) {
        try {
            azureRunnable.run();
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            log.warn("The azure-batch runner was interrupted before it could {}", action);
        } catch (IOException | RuntimeException exception) {
            log.warn("The azure-batch runner could not {}", action, exception);
        }
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private static void stage(
        AzureBatchOperations operations, InputStream inputStream, String container, String blob)
        throws IOException, InterruptedException {

        Path path = Files.createTempFile("bytechef-azure-batch-input-" + UUID.randomUUID() + "-", ".tmp");

        try {
            try (OutputStream outputStream = Files.newOutputStream(path)) {
                inputStream.transferTo(outputStream);
            }

            operations.putBlob(container, blob, path);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @FunctionalInterface
    private interface AzureRunnable {

        void run() throws IOException, InterruptedException;
    }

    @FunctionalInterface
    private interface LogAppender {

        void append(byte[] buffer, int length);
    }

    private static final class TaskFile {

        private final String fileName;
        private final String jobId;
        private final LogAppender logAppender;
        private long offset;

        private TaskFile(String jobId, String fileName, LogAppender logAppender) {
            this.jobId = jobId;
            this.fileName = fileName;
            this.logAppender = logAppender;
        }

        private void drain(AzureBatchOperations operations, int maxParts) throws IOException, InterruptedException {
            for (int part = 0; part < maxParts; part++) {
                byte[] bytes = operations.readTaskFile(jobId, AzureBatchJobFactory.TASK_ID, fileName, offset);

                if (bytes.length == 0) {
                    return;
                }

                logAppender.append(bytes, bytes.length);

                offset += bytes.length;
            }
        }
    }
}
