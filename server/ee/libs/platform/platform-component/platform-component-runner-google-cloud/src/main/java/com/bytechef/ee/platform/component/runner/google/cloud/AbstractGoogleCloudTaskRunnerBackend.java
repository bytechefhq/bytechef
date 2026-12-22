/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemoteTaskRunnerBackend;
import com.google.api.client.http.HttpResponseException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the Google Cloud runners share: the connection, the objects a run stages in Cloud Storage, and how a job that
 * left no output is explained.
 *
 * <p>
 * A job's standard output comes back in its output archive, exact and in order, and not from Cloud Logging, which takes
 * lines that look like JSON apart and delivers late. Cloud Logging is read only for a job that left no archive.
 *
 * @author Ivica Cardic
 * @version ee
 */
public abstract class AbstractGoogleCloudTaskRunnerBackend implements RemoteTaskRunnerBackend {

    protected static final String BUCKET_ATTRIBUTE = "bucket";
    protected static final String PREFIX_ATTRIBUTE = "prefix";

    private static final Logger log = LoggerFactory.getLogger(AbstractGoogleCloudTaskRunnerBackend.class);

    private static final int LOG_ATTEMPTS = 3;
    private static final int LOG_LINES = 200;
    private static final int MAX_CAUSE_DEPTH = 16;

    private final Duration minimumPollInterval;
    private final GoogleCloudOperationsFactory operationsFactory;

    protected AbstractGoogleCloudTaskRunnerBackend(
        GoogleCloudOperationsFactory operationsFactory, Duration minimumPollInterval) {

        this.operationsFactory = operationsFactory;
        this.minimumPollInterval = minimumPollInterval;
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("googleCloud", 1));
    }

    @Override
    public @Nullable InputStream collect(RemoteJobHandle handle, Deadline completionDeadline, RemoteJobContext context)
        throws InterruptedException {

        GoogleCloudOperations operations = operations(context);

        try {
            InputStream inputStream = operations.getObject(
                attribute(handle, BUCKET_ATTRIBUTE),
                attribute(handle, PREFIX_ATTRIBUTE) + GoogleCloudJobNames.OUTPUT_OBJECT);

            if (inputStream == null) {
                operations.close();

                return null;
            }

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
            operations.close();

            throw failure("collecting the outputs", exception);
        } catch (RuntimeException exception) {
            operations.close();

            throw exception;
        }
    }

    protected String attribute(RemoteJobHandle handle, String name) {
        String value = handle.attributes()
            .get(name);

        if (value == null) {
            throw new IllegalStateException("The %s job handle %s has no %s".formatted(getType(), handle.id(), name));
        }

        return value;
    }

    protected GoogleCloudConnectionSettings connectionSettings(RemoteJobContext context) {
        ComponentConnection connection = context.connection();

        if (connection == null) {
            throw new IllegalArgumentException(
                "The %s runner needs a connection; select one in the task's connections".formatted(getTitle()));
        }

        return GoogleCloudConnectionSettings.of(connection);
    }

    protected void deleteStagedObjects(
        GoogleCloudOperations operations, @Nullable String bucket, @Nullable String prefix) {

        if (bucket == null || prefix == null) {
            return;
        }

        quietly(
            "delete the staged input",
            () -> operations.deleteObject(bucket, prefix + GoogleCloudJobNames.INPUT_OBJECT));
        quietly(
            "delete the staged output",
            () -> operations.deleteObject(bucket, prefix + GoogleCloudJobNames.OUTPUT_OBJECT));
    }

    /**
     * The exit of a job that has ended. The output archive is written whatever the code's own exit code was, so without
     * one the reported exit code belongs to a failed download or upload, or to a job that was killed, and not to the
     * code.
     *
     * @param exitCode what the service reported, if anything
     */
    protected RemoteJobExit exit(
        GoogleCloudOperations operations, RemoteJobHandle handle, @Nullable Integer exitCode, String reason,
        String logFilter, RemoteLogSink logSink, RemoteJobContext context) throws InterruptedException, IOException {

        boolean hasOutput = operations.objectExists(
            attribute(handle, BUCKET_ATTRIBUTE),
            attribute(handle, PREFIX_ATTRIBUTE) + GoogleCloudJobNames.OUTPUT_OBJECT);

        if (hasOutput && exitCode != null) {
            return RemoteJobExit.of(exitCode);
        }

        appendLog(operations, logFilter, LOG_ATTEMPTS, logSink, context);

        return new RemoteJobExit(true, null, "it left no output: " + reason);
    }

    protected IllegalStateException failure(String phase, IOException exception) throws InterruptedException {
        if (isInterrupt(exception)) {
            Thread.interrupted();

            InterruptedException interruptedException = new InterruptedException(
                "Interrupted while the %s runner was %s".formatted(getType(), phase));

            interruptedException.initCause(exception);

            throw interruptedException;
        }

        return clientFailure(phase, exception);
    }

    protected IllegalStateException findFailure(IOException exception) {
        if (isInterrupt(exception)) {
            Thread.currentThread()
                .interrupt();

            return new IllegalStateException(
                "Interrupted while the %s runner was looking for a job to resume".formatted(getType()), exception);
        }

        return clientFailure("looking for a job to resume", exception);
    }

    protected GoogleCloudOperations operations(RemoteJobContext context) {
        return operationsFactory.create(
            connectionSettings(context), GoogleCloudParameters.region(getType(), context.runnerParameters()));
    }

    protected Duration pollInterval(Parameters runnerParameters) {
        Duration interval = GoogleCloudParameters.completionCheckInterval(getType(), runnerParameters);

        return interval.compareTo(minimumPollInterval) < 0 ? minimumPollInterval : interval;
    }

    protected void quietly(String action, IoRunnable ioRunnable) {
        try {
            ioRunnable.run();
        } catch (IOException | RuntimeException exception) {
            log.warn("The {} runner could not {}", getType(), action, exception);
        }
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    protected void stageInput(
        GoogleCloudOperations operations, InputStream inputArchive, String bucket, String prefix) throws IOException {

        Path archivePath = Files.createTempFile(
            "bytechef-" + getType() + "-input-" + UUID.randomUUID() + "-", ".tar");

        try {
            try (OutputStream archiveOutputStream = Files.newOutputStream(archivePath)) {
                inputArchive.transferTo(archiveOutputStream);
            }

            operations.putObject(bucket, prefix + GoogleCloudJobNames.INPUT_OBJECT, archivePath);
        } finally {
            Files.deleteIfExists(archivePath);
        }
    }

    protected RemoteJobExit timedOut(
        GoogleCloudOperations operations, String logFilter, RemoteLogSink logSink, RemoteJobContext context)
        throws InterruptedException {

        appendLog(operations, logFilter, 1, logSink, context);

        return RemoteJobExit.timedOut();
    }

    protected static String text(@Nullable String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    /**
     * Runs a cleanup that an interrupt pending on this thread must not cut short.
     */
    protected static void uninterrupted(Runnable runnable) {
        boolean interrupted = Thread.interrupted();

        try {
            runnable.run();
        } finally {
            if (interrupted) {
                Thread.currentThread()
                    .interrupt();
            }
        }
    }

    private void appendLog(
        GoogleCloudOperations operations, String logFilter, int attempts, RemoteLogSink logSink,
        RemoteJobContext context) throws InterruptedException {

        String projectId = connectionSettings(context).projectId();

        for (int attempt = 1; attempt <= attempts; attempt++) {
            List<String> lines;

            try {
                lines = operations.readLog(projectId, logFilter, LOG_LINES);
            } catch (IOException | RuntimeException exception) {
                log.warn("The {} runner could not read the job's log", getType(), exception);

                return;
            }

            if (!lines.isEmpty()) {
                byte[] bytes = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);

                logSink.appendStdout(bytes, bytes.length);

                return;
            }

            if (attempt < attempts) {
                Thread.sleep(pollInterval(context.runnerParameters()).toMillis());
            }
        }
    }

    private IllegalStateException clientFailure(String phase, IOException exception) {
        if (exception instanceof HttpResponseException httpResponseException) {
            return new IllegalStateException(
                "The %s runner failed while %s: %s".formatted(
                    getType(), phase, GoogleCloudErrors.describe(httpResponseException)),
                exception);
        }

        return new IllegalStateException(
            "The %s runner failed while %s: no response from Google Cloud".formatted(getType(), phase), exception);
    }

    private static boolean isInterrupt(Throwable exception) {
        if (Thread.currentThread()
            .isInterrupted()) {

            return true;
        }

        Throwable cause = exception;

        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof InterruptedException ||
                (cause instanceof InterruptedIOException && !(cause instanceof SocketTimeoutException))) {

                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }

    @FunctionalInterface
    protected interface IoRunnable {

        void run() throws IOException;
    }
}
