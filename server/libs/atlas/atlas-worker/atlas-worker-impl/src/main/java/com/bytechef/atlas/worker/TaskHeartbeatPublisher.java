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

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.TaskHeartbeatApplicationEvent;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Tells the coordinator which tasks this worker is running, so a task whose worker died does not stay started forever.
 *
 * @author Ivica Cardic
 */
public class TaskHeartbeatPublisher {

    private static final Logger log = LoggerFactory.getLogger(TaskHeartbeatPublisher.class);

    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, TenantTaskExecutions> tenantTaskExecutionsMap = new HashMap<>();

    @SuppressFBWarnings("EI")
    public TaskHeartbeatPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    /**
     * Also sent when no task runs: the coordinator trusts a missing heartbeat only while it receives others.
     * <p>
     * It has a fixed rate, because the scheduler runs all methods with a fixed delay on one thread, where a slow one
     * would hold the heartbeats back.
     */
    @Scheduled(fixedRateString = "PT30S")
    public void publishHeartbeats() {
        Map<String, TaskHeartbeatApplicationEvent> taskHeartbeatApplicationEventMap = createHeartbeatEvents();

        taskHeartbeatApplicationEventMap.forEach((tenantId, taskHeartbeatApplicationEvent) -> {
            try {
                TenantContext.runWithTenantId(
                    tenantId, () -> eventPublisher.publishEvent(taskHeartbeatApplicationEvent));
            } catch (RuntimeException exception) {
                log.warn("Could not send the heartbeat of the running tasks of tenant {}", tenantId, exception);

                addFinishedIds(tenantId, taskHeartbeatApplicationEvent.getFinishedTaskExecutionIds());
            }
        });
    }

    synchronized void onTaskStarted(TaskExecution taskExecution) {
        TenantTaskExecutions tenantTaskExecutions = tenantTaskExecutionsMap.computeIfAbsent(
            TenantContext.getCurrentTenantId(), tenantId -> new TenantTaskExecutions());

        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");

        tenantTaskExecutions.finishedIds.remove(taskExecutionId);
        tenantTaskExecutions.runningTaskExecutions.put(
            taskExecutionId, new RunningTaskExecution(taskExecution, taskExecution.getEndDate()));
    }

    /**
     * Must be called before the result of the task is sent.
     */
    synchronized void onTaskFinished(TaskExecution taskExecution) {
        TenantTaskExecutions tenantTaskExecutions = tenantTaskExecutionsMap.get(TenantContext.getCurrentTenantId());

        if (tenantTaskExecutions != null) {
            long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");

            if (tenantTaskExecutions.runningTaskExecutions.remove(taskExecutionId) != null) {
                tenantTaskExecutions.finishedIds.add(taskExecutionId);
            }
        }
    }

    /**
     * An interrupted task may have sent no result, for example because the worker shuts down. It is not reported as
     * finished, so the coordinator finds it when nothing else ends it.
     */
    synchronized void onTaskInterrupted(TaskExecution taskExecution) {
        TenantTaskExecutions tenantTaskExecutions = tenantTaskExecutionsMap.get(TenantContext.getCurrentTenantId());

        if (tenantTaskExecutions != null) {
            tenantTaskExecutions.runningTaskExecutions.remove(Validate.notNull(taskExecution.getId(), "id"));
        }
    }

    private synchronized void addFinishedIds(String tenantId, List<Long> finishedIds) {
        if (finishedIds.isEmpty()) {
            return;
        }

        TenantTaskExecutions tenantTaskExecutions = tenantTaskExecutionsMap.computeIfAbsent(
            tenantId, key -> new TenantTaskExecutions());

        for (long finishedId : finishedIds) {
            if (!tenantTaskExecutions.runningTaskExecutions.containsKey(finishedId)) {
                tenantTaskExecutions.finishedIds.add(finishedId);
            }
        }
    }

    private synchronized Map<String, TaskHeartbeatApplicationEvent> createHeartbeatEvents() {
        Map<String, TaskHeartbeatApplicationEvent> taskHeartbeatApplicationEventMap = new HashMap<>();

        tenantTaskExecutionsMap.forEach((tenantId, tenantTaskExecutions) -> {
            taskHeartbeatApplicationEventMap.put(
                tenantId,
                new TaskHeartbeatApplicationEvent(
                    tenantTaskExecutions.getRunningIds(),
                    new ArrayList<>(tenantTaskExecutions.finishedIds)));

            tenantTaskExecutions.finishedIds.clear();
        });

        tenantTaskExecutionsMap.values()
            .removeIf(tenantTaskExecutions -> tenantTaskExecutions.runningTaskExecutions.isEmpty());

        if (taskHeartbeatApplicationEventMap.isEmpty()) {
            taskHeartbeatApplicationEventMap.put(
                TenantContext.DEFAULT_TENANT_ID, new TaskHeartbeatApplicationEvent(List.of(), List.of()));
        }

        return taskHeartbeatApplicationEventMap;
    }

    /**
     * @param initialEndDate the end date at the start: a task that goes on after a pause still has the one of its pause
     */
    private record RunningTaskExecution(TaskExecution taskExecution, @Nullable Instant initialEndDate) {

        /**
         * The post and finalize tasks run after the end date is set, and the worker sends the result after them.
         */
        private boolean isEnded() {
            List<WorkflowTask> postTasks = taskExecution.getPost();
            List<WorkflowTask> finalizeTasks = taskExecution.getFinalize();

            return postTasks.isEmpty() && finalizeTasks.isEmpty()
                && !Objects.equals(taskExecution.getEndDate(), initialEndDate);
        }
    }

    private static class TenantTaskExecutions {

        private final Set<Long> finishedIds = new HashSet<>();
        private final Map<Long, RunningTaskExecution> runningTaskExecutions = new HashMap<>();

        private List<Long> getRunningIds() {
            return runningTaskExecutions.entrySet()
                .stream()
                .filter(entry -> !entry.getValue()
                    .isEnded())
                .map(Map.Entry::getKey)
                .toList();
        }
    }
}
