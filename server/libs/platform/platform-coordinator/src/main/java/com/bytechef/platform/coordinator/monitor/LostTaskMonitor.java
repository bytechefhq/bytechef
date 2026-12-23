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

package com.bytechef.platform.coordinator.monitor;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.event.listener.TaskHeartbeatApplicationEventListener;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Fails the tasks whose worker stopped sending heartbeats, so their run ends or, when the task has retries left, goes
 * on with another worker. A Spring Agent is run again also without a retry of its own, because it goes on after the
 * agents that already finished.
 *
 * @author Ivica Cardic
 */
public class LostTaskMonitor {

    static final Duration HEARTBEAT_TIMEOUT = Duration.ofMinutes(5);
    static final int MAX_ADDITIONAL_RETRIES = 3;

    private static final Logger log = LoggerFactory.getLogger(LostTaskMonitor.class);

    private static final String LOST_TASK_REASON = "The worker that ran the task stopped responding";
    private static final String SPRING_AGENT_TYPE_PREFIX = "springAgent/";

    private final ApplicationEventPublisher eventPublisher;
    private final TaskExecutionService taskExecutionService;
    private final TaskHeartbeatApplicationEventListener taskHeartbeatApplicationEventListener;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public LostTaskMonitor(
        ApplicationEventPublisher eventPublisher, TaskExecutionService taskExecutionService,
        TaskHeartbeatApplicationEventListener taskHeartbeatApplicationEventListener, TenantService tenantService) {

        this.eventPublisher = eventPublisher;
        this.taskExecutionService = taskExecutionService;
        this.taskHeartbeatApplicationEventListener = taskHeartbeatApplicationEventListener;
        this.tenantService = tenantService;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    @SchedulerLock(name = "lostTaskMonitor", lockAtLeastFor = "PT10S", lockAtMostFor = "PT10M")
    public void failLostTasks() {
        Instant now = Instant.now();

        if (!taskHeartbeatApplicationEventListener.isReceivingHeartbeats(now)) {
            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, () -> failCurrentTenantLostTasks(now));
            } catch (RuntimeException exception) {
                log.warn("The search for lost tasks failed for tenant {}", tenantId, exception);
            }
        }
    }

    private void failCurrentTenantLostTasks(Instant now) {
        List<TaskExecution> taskExecutions = taskExecutionService.claimLostTaskExecutions(
            now.minus(HEARTBEAT_TIMEOUT));

        for (TaskExecution taskExecution : taskExecutions) {
            log.warn(
                "Task id={} of job id={} has had no heartbeat for {}", taskExecution.getId(), taskExecution.getJobId(),
                HEARTBEAT_TIMEOUT);

            taskExecution.setError(new ExecutionError(LOST_TASK_REASON, List.of()));
            taskExecution.putMetadata(MetadataConstants.LOST_TASK, true);

            if (canRunAgain(taskExecution)) {
                taskExecution.setMaxRetries(taskExecution.getMaxRetries() + 1);
            }

            eventPublisher.publishEvent(new TaskExecutionErrorEvent(taskExecution));
        }
    }

    private static boolean canRunAgain(TaskExecution taskExecution) {
        String type = taskExecution.getType();

        if (!type.startsWith(SPRING_AGENT_TYPE_PREFIX)) {
            return false;
        }

        WorkflowTask workflowTask = taskExecution.getWorkflowTask();

        return taskExecution.getMaxRetries() < workflowTask.getMaxRetries() + MAX_ADDITIONAL_RETRIES;
    }
}
