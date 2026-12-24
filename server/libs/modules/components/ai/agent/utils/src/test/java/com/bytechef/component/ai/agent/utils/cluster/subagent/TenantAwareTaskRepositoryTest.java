/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.agent.utils.cluster.subagent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.tenant.TenantContext;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springaicommunity.agent.tools.task.repository.BackgroundTask;

/**
 * @author Ivica Cardic
 */
class TenantAwareTaskRepositoryTest {

    private ExecutorService executorService;

    @BeforeEach
    void setUp() {
        executorService = Executors.newVirtualThreadPerTaskExecutor();
    }

    @AfterEach
    void tearDown() {
        executorService.shutdownNow();
    }

    @Test
    void testUnknownTaskIdYieldsAnActionableResultInsteadOfNull() {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        BackgroundTask backgroundTask = taskRepository.getTasks("never-started");

        assertThat(backgroundTask).isNotNull();
        assertThat(backgroundTask.isCompleted()).isTrue();
        assertThat(backgroundTask.getResult()).contains("never-started");
        assertThat(backgroundTask.getResult()).containsIgnoringCase("re-issue");
    }

    @Test
    void testStartedTaskIsReturnedAndCompletes() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        BackgroundTask backgroundTask = taskRepository.putTask("task-1", () -> "done");

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();

        assertThat(taskRepository.getTasks("task-1")
            .getResult()).isEqualTo("done");
    }

    @Test
    void testTenantContextIsCarriedOntoTheBackgroundThread() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        AtomicReference<String> backgroundTenantId = new AtomicReference<>();

        BackgroundTask backgroundTask = TenantContext.callWithTenantId(
            "bytechef_000042",
            () -> taskRepository.putTask("task-1", () -> {
                backgroundTenantId.set(TenantContext.getCurrentTenantId());

                return "done";
            }));

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();

        assertThat(backgroundTenantId.get()).isEqualTo("bytechef_000042");
    }

    @Test
    void testAiUsageContextIsCarriedOntoTheBackgroundThread() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .jobId(5L)
            .build();
        AtomicReference<AiUsageContext> backgroundAiUsageContext = new AtomicReference<>();

        BackgroundTask backgroundTask = AiUsageContextHolder.callWith(
            aiUsageContext,
            () -> taskRepository.putTask("task-1", () -> {
                backgroundAiUsageContext.set(AiUsageContextHolder.fetchCurrent());

                return "done";
            }));

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();

        assertThat(backgroundAiUsageContext.get()).isEqualTo(aiUsageContext);
    }

    @Test
    void testCarriesTheCurrentCallToTheBackgroundTask() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        ClusterElementCallRef ref = new ClusterElementCallRef("call-1", "subagent_1");
        AtomicReference<ClusterElementCallRef> backgroundRef = new AtomicReference<>();

        BackgroundTask backgroundTask = ClusterElementCallScope.callWith(
            ref,
            () -> taskRepository.putTask("task-1", () -> {
                backgroundRef.set(ClusterElementCallScope.current());

                return "done";
            }));

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();

        assertThat(backgroundRef.get()).isEqualTo(ref);
    }

    @Test
    void testRemovedTaskFallsBackToTheActionableResult() {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        taskRepository.putTask("task-1", () -> "done");
        taskRepository.removeTask("task-1");

        assertThat(taskRepository.getTasks("task-1")
            .getResult()).containsIgnoringCase("re-issue");
    }

    @Test
    void testAStoppedTaskIsInterruptedAndReportsThatItWasStopped() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        CountDownLatch interrupted = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        AtomicReference<AgentStopSignal> agentStopSignalReference = new AtomicReference<>();

        BackgroundTask backgroundTask = AgentStopSignal.callAgentTurn(() -> {
            agentStopSignalReference.set(AgentStopSignal.fetchCurrent());

            return taskRepository.putTask("task-1", () -> {
                started.countDown();

                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException interruptedException) {
                    interrupted.countDown();
                }

                return "done";
            });
        });

        assertThat(started.await(20, TimeUnit.SECONDS)).isTrue();
        assertThat(backgroundTask.isCompleted()).isFalse();

        AgentStopSignal agentStopSignal = agentStopSignalReference.get();

        agentStopSignal.stop();

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();
        assertThat(backgroundTask.getStatus()).contains("was stopped");
        assertThat(backgroundTask.getResult()).isNull();
        assertThat(interrupted.await(20, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void testATaskStartedAfterTheStopDoesNotRunToSuccess() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        BackgroundTask backgroundTask = AgentStopSignal.callAgentTurn(() -> {
            AgentStopSignal agentStopSignal = Objects.requireNonNull(AgentStopSignal.fetchCurrent());

            agentStopSignal.stop();

            return taskRepository.putTask("task-1", () -> {
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException interruptedException) {
                    throw new IllegalStateException(interruptedException);
                }

                return "done";
            });
        });

        assertThat(backgroundTask.waitForCompletion(5000L)).isTrue();
        assertThat(backgroundTask.getStatus()).contains("was stopped");
    }

    @Test
    void testATaskStartedOnTheInterruptedThreadOfARunningTurnIsStopped() throws Exception {
        TenantAwareTaskRepository taskRepository = new TenantAwareTaskRepository(executorService);

        try {
            AgentStopSignal.callAgentTurn(() -> {
                Thread thread = Thread.currentThread();

                thread.interrupt();

                BackgroundTask backgroundTask = taskRepository.putTask("task-1", () -> {
                    try {
                        new CountDownLatch(1).await();
                    } catch (InterruptedException interruptedException) {
                        throw new IllegalStateException(interruptedException);
                    }

                    return "done";
                });

                assertThat(backgroundTask.isCompleted()).isTrue();
                assertThat(backgroundTask.getStatus()).contains("was stopped");

                return backgroundTask;
            });
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }
    }
}
