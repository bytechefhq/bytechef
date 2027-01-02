/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.batch;

import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.PARENT;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.connection;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.context;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.request;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.responseException;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.google.cloud.FakeGoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.CollectingSink;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.JobStatus;
import com.google.api.services.batch.v1.model.Runnable;
import com.google.api.services.batch.v1.model.StatusEvent;
import com.google.api.services.batch.v1.model.Task;
import com.google.api.services.batch.v1.model.TaskExecution;
import com.google.api.services.batch.v1.model.TaskSpec;
import com.google.api.services.batch.v1.model.TaskStatus;
import java.io.ByteArrayInputStream;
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
class GoogleBatchTaskRunnerBackendTest {

    private static final String JOB_ID = GoogleCloudJobNames.jobNamePrefix(KEY) + "abcd1234";
    private static final String JOB_NAME = PARENT + "/jobs/" + JOB_ID;
    private static final String OUTPUT = "acme-staging/bytechef/" + JOB_ID + "/output.tar";

    private final FakeGoogleCloudOperations operations = new FakeGoogleCloudOperations();
    private final GoogleBatchTaskRunnerBackend backend = new GoogleBatchTaskRunnerBackend(
        operations.factory(), Duration.ofMillis(5));

    @AfterEach
    void testEveryClientIsClosed() {
        assertThat(operations.openCount()).isZero();
    }

    @Test
    void testValidate() {
        backend.validate(request(parameters()), context(parameters()));

        assertThatThrownBy(
            () -> backend.validate(request(parameters()), context(parameters(), connection(), Duration.ofDays(7))))
                .hasMessageContaining("7 days");

        Map<String, Object> badRegion = parameters();

        badRegion.put("region", "evil.example/");

        assertThatThrownBy(() -> backend.validate(request(badRegion), context(badRegion)))
            .hasMessageContaining("region");

        Map<String, Object> noExternalIp = parameters();

        noExternalIp.put("noExternalIp", true);

        assertThatThrownBy(() -> backend.validate(request(noExternalIp), context(noExternalIp)))
            .hasMessageContaining("subnetwork");
    }

    @Test
    void testSubmitStagesTheInputAndCreatesTheJob() throws Exception {
        Map<String, Object> parameters = parameters();

        parameters.putAll(
            Map.of(
                "cpu", "0.5", "memory", 512, "machineType", "e2-small", "spot", true, "network", "default",
                "serviceAccount", "code@acme-project.iam.gserviceaccount.com"));

        RemoteJobHandle handle = backend.submit(
            spec(parameters, List.of("python3"), "script.py", "/bytechef/work"), input(), deadline(),
            context(parameters));

        assertThat(handle.id()).startsWith(PARENT + "/jobs/" + GoogleCloudJobNames.jobNamePrefix(KEY));

        String prefix = handle.attributes()
            .get("prefix");

        assertThat(operations.objects).containsKey("acme-staging/" + prefix + "input.tar");
        assertThat(operations.signedValidities).containsOnly(Duration.ofMinutes(70));

        Job job = operations.batchJobs.get(handle.id());

        assertThat(job.getLabels()).containsEntry("bytechef-key", GoogleCloudJobNames.keyHash(KEY));

        TaskSpec taskSpec = job.getTaskGroups()
            .getFirst()
            .getTaskSpec();

        assertThat(taskSpec.getMaxRunDuration()).isEqualTo("3660s");
        assertThat(taskSpec.getComputeResource()
            .getCpuMilli()).isEqualTo(500L);
        assertThat(taskSpec.getRunnables()).extracting(Runnable::getAlwaysRun)
            .containsExactly(null, null, true);
        assertThat(taskSpec.getRunnables()
            .get(1)
            .getContainer()
            .getCommands()).endsWith("sh", "python3", "/bytechef/work/script.py");
        assertThat(taskSpec.getRunnables()
            .get(1)
            .getEnvironment()
            .getVariables()
            .toString()).doesNotContain("https://signed");
        assertThat(job.getAllocationPolicy()
            .getInstances()
            .getFirst()
            .getPolicy()
            .getProvisioningModel()).isEqualTo("SPOT");
        assertThat(job.getAllocationPolicy()
            .getNetwork()
            .getNetworkInterfaces()
            .getFirst()
            .getNetwork()).isEqualTo("global/networks/default");
    }

    @Test
    void testAFailedSubmitRemovesWhatItLeft() {
        operations.failCreate = responseException(403);

        assertThatThrownBy(
            () -> backend.submit(
                spec(parameters(), List.of("python3"), "script.py", "/bytechef/work"), input(), deadline(),
                context(parameters()))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("submitting the job")
                    .hasMessageContaining("HTTP 403");

        assertThat(operations.objects).isEmpty();
        assertThat(operations.calls).anyMatch(call -> call.startsWith("deleteBatchJob "));
    }

    @Test
    void testASucceededJobExitsWithZero() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.batchJobSnapshots.addAll(List.of(job("QUEUED"), job("RUNNING"), job("SUCCEEDED")));

        assertThat(await().exitCode()).isZero();
        assertThat(operations.logFilters).isEmpty();
    }

    @Test
    void testAFailedJobWithAnOutputReportsTheCodesExitCode() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.batchJobSnapshots.add(job("FAILED"));
        operations.batchTasks.add(failedTask(3));

        assertThat(await().exitCode()).isEqualTo(3);
        assertThat(operations.calls).contains("listBatchTasks " + JOB_NAME + "/taskGroups/group0");
    }

    @Test
    void testAFailedJobWithoutAnOutputDoesNotBlameTheCode() throws Exception {
        operations.batchJobSnapshots.add(job("FAILED"));
        operations.batchTasks.add(failedTask(22));
        operations.logLines.addAll(List.of("curl: (22) The requested URL returned error: 403"));

        CollectingSink logSink = new CollectingSink();

        RemoteJobExit exit = backend.await(handle(), deadline(), deadline(), logSink, context(parameters()));

        assertThat(exit.finished()).isTrue();
        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).contains("Job state is set to FAILED");
        assertThat(logSink.stdout.toString()).contains("curl: (22)");
        assertThat(operations.logFilters).containsExactly(
            "logName=\"projects/acme-project/logs/batch_task_logs\" AND labels.job_uid=\"uid-1\"");
    }

    @Test
    void testBatchsOwnFailureCodeIsNotTheCodesExitCode() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.batchJobSnapshots.add(job("FAILED"));
        operations.batchTasks.add(failedTask(50001));

        assertThat(await().exitCode()).isNull();
    }

    @Test
    void testAJobThatNeverStartsFailsWithItsLastEvent() {
        operations.batchJobSnapshots.add(job("SCHEDULED"));

        assertThatThrownBy(
            () -> backend.await(
                handle(), Deadline.after(Duration.ZERO), deadline(), new CollectingSink(), context(parameters())))
                    .hasMessageContaining("did not start")
                    .hasMessageContaining("Job state is set to SCHEDULED");
    }

    @Test
    void testARunningJobTimesOutWithItsLog() throws Exception {
        operations.batchJobSnapshots.add(job("RUNNING"));
        operations.logLines.add("still going");

        CollectingSink logSink = new CollectingSink();

        RemoteJobExit exit = backend.await(
            handle(), deadline(), Deadline.after(Duration.ZERO), logSink, context(parameters()));

        assertThat(exit.finished()).isFalse();
        assertThat(logSink.stdout.toString()).isEqualTo("still going\n");
    }

    @Test
    void testFindPrefersARunningJobAndIgnoresAnEndedOneWithoutOutput() {
        operations.batchJobs.put("1", listed("ended", "FAILED", "2026-01-01T00:00:03Z"));

        assertThat(backend.find(KEY, context(parameters()))).isEmpty();

        operations.objects.put("acme-staging/bytechef/ended/output.tar", new byte[0]);

        assertThat(backend.find(KEY, context(parameters()))).get()
            .extracting(RemoteJobHandle::id)
            .isEqualTo(PARENT + "/jobs/ended");

        operations.batchJobs.put("2", listed("running", "RUNNING", "2026-01-01T00:00:01Z"));

        assertThat(backend.find(KEY, context(parameters()))).get()
            .extracting(RemoteJobHandle::id)
            .isEqualTo(PARENT + "/jobs/running");
    }

    @Test
    void testCollectReturnsTheArchiveAndClosesTheClientWithIt() throws Exception {
        assertThat(backend.collect(handle(), deadline(), context(parameters()))).isNull();

        operations.objects.put(OUTPUT, "tar".getBytes(StandardCharsets.UTF_8));

        try (InputStream inputStream = backend.collect(handle(), deadline(), context(parameters()))) {
            assertThat(operations.openCount()).isEqualTo(1);
            assertThat(inputStream.readAllBytes()).asString()
                .isEqualTo("tar");
        }
    }

    @Test
    void testCleanup() {
        backend.cleanup(handle(), CleanupMode.DETACH, context(parameters()));

        assertThat(operations.calls).isEmpty();

        Thread.currentThread()
            .interrupt();

        backend.cleanup(handle(), CleanupMode.KILL_AND_DELETE, context(parameters()));

        assertThat(Thread.interrupted()).isTrue();
        assertThat(operations.calls).containsExactly(
            "deleteBatchJob " + JOB_NAME, "deleteObject bytechef/" + JOB_ID + "/input.tar",
            "deleteObject bytechef/" + JOB_ID + "/output.tar");
    }

    private RemoteJobExit await() throws InterruptedException {
        return backend.await(handle(), deadline(), deadline(), new CollectingSink(), context(parameters()));
    }

    private static Task failedTask(int exitCode) {
        return new Task().setStatus(new TaskStatus()
            .setState("FAILED")
            .setStatusEvents(List.of(
                new StatusEvent().setDescription("started"),
                new StatusEvent().setTaskExecution(new TaskExecution().setExitCode(exitCode)))));
    }

    private static RemoteJobHandle handle() {
        return new RemoteJobHandle(JOB_NAME, Map.of("bucket", "acme-staging", "prefix", "bytechef/" + JOB_ID + "/"));
    }

    private static InputStream input() {
        return new ByteArrayInputStream(new byte[] {
            1
        });
    }

    private static Job job(String state) {
        return new Job()
            .setName(JOB_NAME)
            .setUid("uid-1")
            .setStatus(new JobStatus()
                .setState(state)
                .setStatusEvents(List.of(
                    new StatusEvent()
                        .setEventTime("2026-01-01T00:00:00Z")
                        .setDescription("Job state is set to " + state))));
    }

    private static Job listed(String jobId, String state, String createTime) {
        return job(state)
            .setName(PARENT + "/jobs/" + jobId)
            .setCreateTime(createTime)
            .setLabels(GoogleCloudJobNames.labels(KEY));
    }
}
