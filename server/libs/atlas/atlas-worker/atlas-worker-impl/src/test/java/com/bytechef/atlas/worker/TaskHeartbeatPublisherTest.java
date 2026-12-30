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

package com.bytechef.atlas.worker;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.TaskHeartbeatApplicationEvent;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TaskHeartbeatPublisherTest {

    private final Map<String, TaskHeartbeatApplicationEvent> events = new HashMap<>();

    private final TaskHeartbeatPublisher taskHeartbeatPublisher = new TaskHeartbeatPublisher(
        event -> events.put(TenantContext.getCurrentTenantId(), (TaskHeartbeatApplicationEvent) event));

    @Test
    void testAnIdleWorkerSendsAnEmptyHeartbeat() {
        taskHeartbeatPublisher.publishHeartbeats();

        TaskHeartbeatApplicationEvent event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).isEmpty();
        assertThat(event.getFinishedTaskExecutionIds()).isEmpty();
    }

    @Test
    void testAFinishedTaskIsReportedOnce() {
        TaskExecution runningTaskExecution = createTaskExecution(1);
        TaskExecution finishedTaskExecution = createTaskExecution(2);

        taskHeartbeatPublisher.onTaskStarted(runningTaskExecution);
        taskHeartbeatPublisher.onTaskStarted(finishedTaskExecution);
        taskHeartbeatPublisher.onTaskFinished(finishedTaskExecution);

        taskHeartbeatPublisher.publishHeartbeats();

        TaskHeartbeatApplicationEvent event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).containsExactly(1L);
        assertThat(event.getFinishedTaskExecutionIds()).containsExactly(2L);

        taskHeartbeatPublisher.publishHeartbeats();

        event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).containsExactly(1L);
        assertThat(event.getFinishedTaskExecutionIds()).isEmpty();
    }

    @Test
    void testATaskThatHasEndedIsNoLongerReportedAsRunning() {
        TaskExecution endedTaskExecution = createTaskExecution(1);
        TaskExecution resumedTaskExecution = createTaskExecution(2);

        resumedTaskExecution.setEndDate(Instant.now());

        taskHeartbeatPublisher.onTaskStarted(endedTaskExecution);
        taskHeartbeatPublisher.onTaskStarted(resumedTaskExecution);

        endedTaskExecution.setEndDate(Instant.now());

        taskHeartbeatPublisher.publishHeartbeats();

        TaskHeartbeatApplicationEvent event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).containsExactly(2L);
    }

    @Test
    void testATaskIsReportedWhileItsFinalizeTasksRun() {
        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(
                new WorkflowTask(
                    Map.of(
                        "finalize", List.of(Map.of("name", "cleanup", "type", "type/v1/cleanup")), "name", "name",
                        "type", "type/v1/action")))
            .build();

        taskExecution.setId(1L);

        taskHeartbeatPublisher.onTaskStarted(taskExecution);

        taskExecution.setEndDate(Instant.now());

        taskHeartbeatPublisher.publishHeartbeats();

        TaskHeartbeatApplicationEvent event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).containsExactly(1L);
    }

    @Test
    void testAnInterruptedTaskIsNotReportedAsFinished() {
        TaskExecution taskExecution = createTaskExecution(1);

        taskHeartbeatPublisher.onTaskStarted(taskExecution);
        taskHeartbeatPublisher.onTaskInterrupted(taskExecution);
        taskHeartbeatPublisher.onTaskFinished(taskExecution);

        taskHeartbeatPublisher.publishHeartbeats();

        TaskHeartbeatApplicationEvent event = events.get(TenantContext.DEFAULT_TENANT_ID);

        assertThat(event.getRunningTaskExecutionIds()).isEmpty();
        assertThat(event.getFinishedTaskExecutionIds()).isEmpty();
    }

    @Test
    void testAFinishedTaskIsReportedAgainWhenTheHeartbeatCannotBeSent() {
        AtomicBoolean brokerDown = new AtomicBoolean(true);
        List<TaskHeartbeatApplicationEvent> sentEvents = new ArrayList<>();

        TaskHeartbeatPublisher publisher = new TaskHeartbeatPublisher(event -> {
            if (brokerDown.getAndSet(false)) {
                throw new IllegalStateException("broker is down");
            }

            sentEvents.add((TaskHeartbeatApplicationEvent) event);
        });

        TaskExecution taskExecution = createTaskExecution(1);

        publisher.onTaskStarted(taskExecution);
        publisher.onTaskFinished(taskExecution);

        publisher.publishHeartbeats();
        publisher.publishHeartbeats();

        assertThat(sentEvents).hasSize(1);
        assertThat(sentEvents.getFirst()
            .getFinishedTaskExecutionIds()).containsExactly(1L);
    }

    @Test
    void testEachTenantGetsItsOwnHeartbeat() {
        TenantContext.runWithTenantId(
            "first", () -> taskHeartbeatPublisher.onTaskStarted(createTaskExecution(1)));
        TenantContext.runWithTenantId(
            "second", () -> taskHeartbeatPublisher.onTaskStarted(createTaskExecution(1)));

        taskHeartbeatPublisher.publishHeartbeats();

        assertThat(events).containsOnlyKeys("first", "second");
    }

    private static TaskExecution createTaskExecution(long id) {
        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(new WorkflowTask(Map.of("name", "name", "type", "type/v1/action")))
            .build();

        taskExecution.setId(id);

        return taskExecution;
    }
}
