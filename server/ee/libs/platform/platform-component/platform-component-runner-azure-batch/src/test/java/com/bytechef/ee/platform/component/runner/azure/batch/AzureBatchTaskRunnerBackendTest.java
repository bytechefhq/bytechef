/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.connection;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.context;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.request;
import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.azure.batch.AzureBatchOperations.BatchJob;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureBatchOperations.BatchTask;
import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AzureBatchTaskRunnerBackendTest {

    private static final String JOB_ID = AzureBatchJobNames.jobIdPrefix(KEY) + "abcd1234";
    private static final String OUTPUT = "staging/bytechef/" + JOB_ID + "/output.tar";

    private final FakeAzureBatchOperations operations = new FakeAzureBatchOperations();
    private final AzureBatchTaskRunnerBackend backend = new AzureBatchTaskRunnerBackend(
        operations.factory(), Duration.ofMillis(5));

    @AfterEach
    void testEveryClientIsClosed() {
        assertThat(operations.openCount).isZero();
    }

    @Test
    void testValidate() {
        backend.validate(request(parameters()), context());

        for (String name : List.of("poolId", "container")) {
            Map<String, Object> parameters = parameters();

            parameters.put(name, "not/valid");

            assertThatThrownBy(() -> backend.validate(request(parameters), context(parameters, connection())))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void testSubmit() throws Exception {
        RemoteJobHandle handle = submit();

        String jobId = handle.id();

        assertThat(jobId).startsWith(AzureBatchJobNames.jobIdPrefix(KEY))
            .hasSizeLessThanOrEqualTo(64);
        assertThat(operations.blobs).containsKeys(
            "staging/bytechef/" + jobId + "/input.tar", "staging/bytechef/" + jobId + "/bytechef-run.sh");
        assertThat(operations.validities).containsOnly(Duration.ofMinutes(70));
        assertThat(operations.createdJobs.get(jobId)
            .get("poolInfo")).isEqualTo(Map.of("poolId", "linux-pool"));
        assertThat(operations.calls).containsExactly("endJobWithItsTask " + jobId);

        Map<String, ?> task = operations.createdTasks.get(jobId);

        assertThat(task.get("commandLine")).isEqualTo("bytechef-run.sh");
        assertThat(task.get("constraints")).isEqualTo(
            Map.of("maxTaskRetryCount", 0, "maxWallClockTime", "PT1H1M"));
        assertThat(task.get("outputFiles")
            .toString()).contains("bytechef/" + jobId + "/output.tar");
    }

    @Test
    void testAFailedSubmitRemovesWhatItLeft() {
        operations.failCreateTask = new AzureServiceException("PoolNotFound: The pool does not exist", 404);

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("submitting the job")
            .hasMessageContaining("PoolNotFound");

        assertThat(operations.blobs).isEmpty();
        assertThat(operations.calls).anyMatch(call -> call.startsWith("deleteJob "));
    }

    @Test
    void testAwaitFollowsBothStreamsAndReturnsTheExitCode() throws Exception {
        operations.blobs.put(OUTPUT, new byte[0]);
        operations.files.putAll(Map.of("stdout.txt", "first line\nsecond", "stderr.txt", "warning"));
        operations.taskSnapshots.addAll(
            List.of(task("active", null, null), task("running", null, null), task("completed", 3, null)));

        CollectingSink logSink = new CollectingSink();

        RemoteJobExit exit = backend.await(handle(), deadline(), deadline(), logSink, context());

        assertThat(exit.exitCode()).isEqualTo(3);
        assertThat(logSink.stdout.toString()).isEqualTo("first line\nsecond");
        assertThat(logSink.stderr.toString()).isEqualTo("warning");
    }

    @Test
    void testAnOutageDoesNotEndTheWait() throws Exception {
        operations.blobs.put(OUTPUT, new byte[0]);
        operations.pollFailures.addAll(List.of(new IOException("reset"), new AzureServiceException("busy", 503)));
        operations.taskSnapshots.add(task("completed", 0, null));

        assertThat(backend.await(handle(), deadline(), deadline(), new CollectingSink(), context())
            .exitCode()).isZero();
        assertThat(operations.pollFailures).isEmpty();
    }

    @Test
    void testATaskWithoutOutputDoesNotBlameTheCode() throws Exception {
        operations.taskSnapshots.add(task("completed", null, "ContainerInvalidImage: not found"));

        RemoteJobExit exit = backend.await(handle(), deadline(), deadline(), new CollectingSink(), context());

        assertThat(exit.finished()).isTrue();
        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).contains("ContainerInvalidImage");
    }

    @Test
    void testTheTwoDeadlines() throws Exception {
        operations.taskSnapshots.add(task("active", null, null));

        assertThatThrownBy(
            () -> backend.await(
                handle(), Deadline.after(Duration.ZERO), deadline(), new CollectingSink(), context()))
                    .hasMessageContaining("did not start");

        operations.taskSnapshots.clear();
        operations.taskSnapshots.add(task("running", null, null));

        assertThat(
            backend.await(
                handle(), Deadline.after(Duration.ZERO), Deadline.after(Duration.ZERO), new CollectingSink(),
                context())
                .finished()).isFalse();
    }

    @Test
    void testFind() {
        operations.jobs.add(new BatchJob("deleted", "2026-01-01T00:00:09Z", "deleting"));
        operations.jobs.add(new BatchJob("ended", "2026-01-01T00:00:03Z", "completed"));
        operations.tasks.put("deleted", task("running", null, null));
        operations.tasks.put("ended", task("completed", 0, null));

        assertThat(backend.find(KEY, context())).isEmpty();

        operations.blobs.put("staging/bytechef/ended/output.tar", new byte[0]);

        assertThat(backend.find(KEY, context())).get()
            .extracting(RemoteJobHandle::id)
            .isEqualTo("ended");

        operations.jobs.add(new BatchJob("running", "2026-01-01T00:00:01Z", "active"));
        operations.tasks.put("running", task("running", null, null));

        assertThat(backend.find(KEY, context())).get()
            .extracting(RemoteJobHandle::id)
            .isEqualTo("running");
    }

    @Test
    void testCollectReturnsTheArchiveAndClosesTheClientWithIt() throws Exception {
        assertThat(backend.collect(handle(), deadline(), context())).isNull();

        operations.blobs.put(OUTPUT, "tar".getBytes(StandardCharsets.UTF_8));

        try (InputStream inputStream = backend.collect(handle(), deadline(), context())) {
            assertThat(operations.openCount).isEqualTo(1);
            assertThat(inputStream.readAllBytes()).asString()
                .isEqualTo("tar");
        }
    }

    @Test
    void testCleanup() {
        backend.cleanup(handle(), CleanupMode.DETACH, context());

        assertThat(operations.calls).isEmpty();

        Thread.currentThread()
            .interrupt();

        backend.cleanup(handle(), CleanupMode.KILL_AND_DELETE, context());

        assertThat(Thread.interrupted()).isTrue();
        assertThat(operations.calls).containsExactly(
            "deleteJob " + JOB_ID, "deleteBlob bytechef/" + JOB_ID + "/input.tar",
            "deleteBlob bytechef/" + JOB_ID + "/bytechef-run.sh", "deleteBlob bytechef/" + JOB_ID + "/output.tar");
    }

    private RemoteJobHandle submit() throws InterruptedException {
        return backend.submit(
            spec("python", "script.py", List.of("python3")), new ByteArrayInputStream(new byte[0]), deadline(),
            context());
    }

    private static RemoteJobHandle handle() {
        return new RemoteJobHandle(JOB_ID, Map.of("container", "staging"));
    }

    private static BatchTask task(String state, Integer exitCode, String failure) {
        return new BatchTask(state, exitCode, failure);
    }

    private static final class CollectingSink implements RemoteLogSink {

        private final StringBuilder stderr = new StringBuilder();
        private final StringBuilder stdout = new StringBuilder();

        @Override
        public void appendStdout(byte[] buffer, int length) {
            stdout.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }

        @Override
        public void appendStderr(byte[] buffer, int length) {
            stderr.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }
    }
}
