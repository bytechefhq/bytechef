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

package com.bytechef.atlas.coordinator.event.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.TaskHeartbeatApplicationEvent;
import com.bytechef.atlas.coordinator.event.TaskStartedApplicationEvent;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Saves when each running task was last known to be alive, and keeps track of whether the heartbeats of the workers
 * reach this coordinator in time. While they do not, a missing heartbeat says nothing about the worker.
 *
 * @author Ivica Cardic
 */
public class TaskHeartbeatApplicationEventListener implements ApplicationEventListener {

    private static final Duration MAX_DELAY = Duration.ofMinutes(1);
    private static final Duration OBSERVATION_PERIOD = Duration.ofMinutes(2);

    private @Nullable Instant firstHeartbeatDate;
    private @Nullable Instant lastDelayedHeartbeatDate;
    private @Nullable Instant lastHeartbeatDate;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI2")
    public TaskHeartbeatApplicationEventListener(TaskExecutionService taskExecutionService) {
        this.taskExecutionService = taskExecutionService;
    }

    /**
     * Returns true when heartbeats have been arriving without delay for a while, so a task without one can be trusted
     * to have lost its worker.
     */
    public synchronized boolean isReceivingHeartbeats(Instant now) {
        Instant observedFrom = now.minus(OBSERVATION_PERIOD);

        return firstHeartbeatDate != null && lastHeartbeatDate != null && firstHeartbeatDate.isBefore(observedFrom) &&
            lastHeartbeatDate.isAfter(observedFrom) &&
            (lastDelayedHeartbeatDate == null || lastDelayedHeartbeatDate.isBefore(observedFrom));
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (applicationEvent instanceof TaskStartedApplicationEvent taskStartedApplicationEvent) {
            if (taskStartedApplicationEvent.isMonitored()) {
                taskExecutionService.saveHeartbeats(
                    List.of(taskStartedApplicationEvent.getTaskExecutionId()), List.of(),
                    taskStartedApplicationEvent.getCreateDate());
            }
        } else if (applicationEvent instanceof TaskHeartbeatApplicationEvent taskHeartbeatApplicationEvent) {
            Instant now = Instant.now();

            // a late heartbeat says nothing about now: another coordinator may have seen the task finish since

            List<Long> finishedTaskExecutionIds = taskHeartbeatApplicationEvent.getFinishedTaskExecutionIds();
            List<Long> runningTaskExecutionIds = isDelayed(taskHeartbeatApplicationEvent.getCreateDate(), now)
                ? List.of() : taskHeartbeatApplicationEvent.getRunningTaskExecutionIds();

            if (!finishedTaskExecutionIds.isEmpty() || !runningTaskExecutionIds.isEmpty()) {
                taskExecutionService.saveHeartbeats(
                    runningTaskExecutionIds, finishedTaskExecutionIds, taskHeartbeatApplicationEvent.getCreateDate());
            }

            registerHeartbeat(taskHeartbeatApplicationEvent.getCreateDate(), now);
        }
    }

    synchronized void registerHeartbeat(Instant createDate, Instant now) {
        // after an outage the other workers need time to report their tasks again

        if (firstHeartbeatDate == null || lastHeartbeatDate == null ||
            lastHeartbeatDate.isBefore(now.minus(OBSERVATION_PERIOD))) {

            firstHeartbeatDate = now;
        }

        lastHeartbeatDate = now;

        if (isDelayed(createDate, now)) {
            lastDelayedHeartbeatDate = now;
        }
    }

    private static boolean isDelayed(Instant createDate, Instant now) {
        return createDate.isBefore(now.minus(MAX_DELAY));
    }
}
