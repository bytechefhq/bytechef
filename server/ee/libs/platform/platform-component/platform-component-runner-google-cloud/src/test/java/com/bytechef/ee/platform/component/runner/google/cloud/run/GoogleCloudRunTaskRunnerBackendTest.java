/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.run;

import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.PARENT;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.connection;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.context;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.request;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.google.cloud.FakeGoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.CollectingSink;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Condition;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Execution;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ExecutionReference;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Job;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Task;
import com.google.api.services.run.v2.model.GoogleCloudRunV2TaskAttemptResult;
import com.google.api.services.run.v2.model.GoogleCloudRunV2TaskTemplate;
import com.google.api.services.run.v2.model.GoogleLongrunningOperation;
import com.google.api.services.run.v2.model.GoogleRpcStatus;
import java.io.ByteArrayInputStream;
import java.io.IOException;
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
class GoogleCloudRunTaskRunnerBackendTest {

    private static final String JOB_ID = GoogleCloudJobNames.jobNamePrefix(KEY) + "abcd1234";
    private static final String JOB_NAME = PARENT + "/jobs/" + JOB_ID;
    private static final String EXECUTION_NAME = JOB_NAME + "/executions/" + JOB_ID + "-xyz";
    private static final String OUTPUT = "acme-staging/bytechef/" + JOB_ID + "/output.tar";

    private final FakeGoogleCloudOperations operations = new FakeGoogleCloudOperations();
    private final GoogleCloudRunTaskRunnerBackend backend = new GoogleCloudRunTaskRunnerBackend(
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

        for (Map.Entry<String, String> entry : Map.of("cpu", "3", "memory", "2 GB")
            .entrySet()) {

            Map<String, Object> parameters = parameters();

            parameters.put(entry.getKey(), entry.getValue());

            assertThatThrownBy(() -> backend.validate(request(parameters), context(parameters)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(entry.getKey());
        }
    }

    @Test
    void testSubmitCreatesTheJobWaitsForItAndRunsIt() throws Exception {
        operations.operationSnapshots.addAll(
            List.of(operation(null), operation(null), operation(true)));
        operations.runOperation = new GoogleLongrunningOperation().setMetadata(Map.of("name", EXECUTION_NAME));

        RemoteJobHandle handle = submit();

        assertThat(handle.id()).isEqualTo(EXECUTION_NAME);

        String jobName = handle.attributes()
            .get("job");
        String prefix = handle.attributes()
            .get("prefix");

        assertThat(operations.calls).containsExactly("runJob " + jobName);
        assertThat(operations.objects).containsKey("acme-staging/" + prefix + "input.tar");
        assertThat(operations.regions).containsOnly("europe-west1");

        GoogleCloudRunV2TaskTemplate taskTemplate = operations.runJobs.get(jobName)
            .getTemplate()
            .getTemplate();

        assertThat(taskTemplate.getMaxRetries()).isZero();
        assertThat(taskTemplate.getTimeout()).isEqualTo("3660s");
        assertThat(taskTemplate.getVolumes()
            .getFirst()
            .getGcs()
            .getMountOptions()).contains("only-dir=" + prefix.substring(0, prefix.length() - 1));
        assertThat(taskTemplate.getContainers()
            .getFirst()
            .getArgs()).endsWith("sh", "python3", "/tmp/bytechef/script.py");
    }

    @Test
    void testSubmitFindsTheExecutionOnTheJobWhenTheAnswerNamesNone() throws Exception {
        FakeGoogleCloudOperations answering = new FakeGoogleCloudOperations() {

            @Override
            public GoogleCloudRunV2Job getRunJob(String name) {
                return new GoogleCloudRunV2Job()
                    .setLatestCreatedExecution(new GoogleCloudRunV2ExecutionReference().setName("e-1"));
            }
        };

        answering.operationSnapshots.add(operation(true));

        RemoteJobHandle handle = new GoogleCloudRunTaskRunnerBackend(answering.factory(), Duration.ofMillis(5)).submit(
            spec(parameters(), List.of("python3"), "script.py", "/tmp/bytechef"),
            new ByteArrayInputStream(new byte[0]), deadline(), context(parameters()));

        assertThat(handle.id()).endsWith("/executions/e-1");
    }

    @Test
    void testAJobCloudRunRejectsIsRemovedAndExplained() {
        operations.operationSnapshots.add(
            operation(true).setError(new GoogleRpcStatus().setMessage("Image 'x' not found.")));

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Image 'x' not found.");

        assertThat(operations.objects).isEmpty();
        assertThat(operations.calls).anyMatch(call -> call.startsWith("deleteRunJob "));
    }

    @Test
    void testASucceededExecutionExitsWithZero() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.executionSnapshots.addAll(
            List.of(
                new GoogleCloudRunV2Execution(), new GoogleCloudRunV2Execution().setRunningCount(1),
                completed().setSucceededCount(1)));

        assertThat(await().exitCode()).isZero();
    }

    @Test
    void testAnOutageDoesNotEndTheWait() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.pollFailures.addAll(
            List.of(new IOException("reset"), GoogleCloudTestSupport.responseException(503)));
        operations.executionSnapshots.add(completed().setSucceededCount(1));

        assertThat(await().exitCode()).isZero();
        assertThat(operations.pollFailures).isEmpty();
    }

    @Test
    void testARefusedPollEndsTheWait() {
        operations.pollFailures.add(GoogleCloudTestSupport.responseException(403));

        assertThatThrownBy(this::await).hasMessageContaining("HTTP 403");
    }

    @Test
    void testAnExecutionThatIsWindingDownHasStarted() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.executionSnapshots.addAll(
            List.of(
                new GoogleCloudRunV2Execution().setRunningCount(1), new GoogleCloudRunV2Execution(),
                completed().setSucceededCount(1)));

        assertThat(
            backend.await(
                handle(), Deadline.after(Duration.ZERO), deadline(), new CollectingSink(), context(parameters()))
                .exitCode()).isZero();
    }

    @Test
    void testAFailedExecutionReportsTheTasksExitCode() throws Exception {
        operations.objects.put(OUTPUT, new byte[0]);
        operations.executionSnapshots.add(completed().setFailedCount(1));
        operations.runTasks.add(
            new GoogleCloudRunV2Task().setLastAttemptResult(new GoogleCloudRunV2TaskAttemptResult().setExitCode(3)));

        assertThat(await().exitCode()).isEqualTo(3);
    }

    @Test
    void testAnExecutionWithoutOutputIsExplained() throws Exception {
        operations.executionSnapshots.add(completed().setFailedCount(1));
        operations.logLines.add("sh: tar: not found");

        CollectingSink logSink = new CollectingSink();

        RemoteJobExit exit = backend.await(handle(), deadline(), deadline(), logSink, context(parameters()));

        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).contains("Memory limit exceeded");
        assertThat(logSink.stdout.toString()).contains("tar: not found");
        assertThat(operations.logFilters.getFirst()).contains("resource.labels.job_name=\"" + JOB_ID + "\"")
            .contains("execution_name\"=\"" + JOB_ID + "-xyz\"");
    }

    @Test
    void testACancelledExecutionHasNoExitCode() throws Exception {
        operations.executionSnapshots.add(completed().setCancelledCount(1));

        assertThat(await().reason()).contains("cancelled");
    }

    @Test
    void testTheTwoDeadlines() throws Exception {
        operations.executionSnapshots.add(new GoogleCloudRunV2Execution());

        assertThatThrownBy(
            () -> backend.await(
                handle(), Deadline.after(Duration.ZERO), deadline(), new CollectingSink(), context(parameters())))
                    .hasMessageContaining("did not start");

        operations.executionSnapshots.clear();
        operations.executionSnapshots.add(new GoogleCloudRunV2Execution().setRunningCount(1));

        assertThat(
            backend.await(
                handle(), Deadline.after(Duration.ZERO), Deadline.after(Duration.ZERO), new CollectingSink(),
                context(parameters()))
                .finished()).isFalse();
    }

    @Test
    void testFindLooksOnlyAtTheKeysJobs() {
        operations.runJobs.put("other", listed(PARENT + "/jobs/bytechef-other-1"));

        assertThat(backend.find(KEY, context(parameters()))).isEmpty();

        operations.runJobs.put(JOB_NAME, listed(JOB_NAME));
        operations.executions.put(JOB_NAME + "/executions/e-1", completed());

        assertThat(backend.find(KEY, context(parameters()))).isEmpty();

        operations.executions.put(JOB_NAME + "/executions/e-1", new GoogleCloudRunV2Execution());

        assertThat(backend.find(KEY, context(parameters()))).get()
            .extracting(RemoteJobHandle::id)
            .isEqualTo(JOB_NAME + "/executions/e-1");
    }

    @Test
    void testCleanupCancelsOnlyAJobItKills() {
        backend.cleanup(handle(), CleanupMode.DELETE, context(parameters()));

        assertThat(operations.calls).first()
            .isEqualTo("deleteRunJob " + JOB_NAME);

        operations.calls.clear();

        backend.cleanup(handle(), CleanupMode.KILL_AND_DELETE, context(parameters()));

        assertThat(operations.calls).startsWith("cancelRunExecution " + EXECUTION_NAME, "deleteRunJob " + JOB_NAME);
    }

    private RemoteJobExit await() throws InterruptedException {
        return backend.await(handle(), deadline(), deadline(), new CollectingSink(), context(parameters()));
    }

    private RemoteJobHandle submit() throws InterruptedException {
        return backend.submit(
            spec(parameters(), List.of("python3"), "script.py", "/tmp/bytechef"),
            new ByteArrayInputStream(new byte[0]), deadline(), context(parameters()));
    }

    private static GoogleCloudRunV2Execution completed() {
        return new GoogleCloudRunV2Execution()
            .setCompletionTime("2026-01-01T00:00:00Z")
            .setConditions(List.of(new GoogleCloudRunV2Condition().setMessage("Memory limit exceeded")));
    }

    private static RemoteJobHandle handle() {
        return new RemoteJobHandle(
            EXECUTION_NAME,
            Map.of("bucket", "acme-staging", "job", JOB_NAME, "prefix", "bytechef/" + JOB_ID + "/"));
    }

    private static GoogleCloudRunV2Job listed(String name) {
        return new GoogleCloudRunV2Job()
            .setName(name)
            .setLatestCreatedExecution(new GoogleCloudRunV2ExecutionReference().setName("e-1"));
    }

    private static GoogleLongrunningOperation operation(Boolean done) {
        return new GoogleLongrunningOperation()
            .setName(PARENT + "/operations/o-1")
            .setDone(done);
    }
}
