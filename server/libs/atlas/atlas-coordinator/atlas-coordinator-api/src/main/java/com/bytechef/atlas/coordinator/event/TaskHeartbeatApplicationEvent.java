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

package com.bytechef.atlas.coordinator.event;

import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import java.util.List;

/**
 * Sent by a worker at a fixed interval, also when it runs no task, so the coordinator notices when a worker dies. Every
 * coordinator receives it.
 *
 * @author Ivica Cardic
 */
public class TaskHeartbeatApplicationEvent extends AbstractEvent implements ApplicationEvent {

    private List<Long> finishedTaskExecutionIds = List.of();
    private List<Long> runningTaskExecutionIds = List.of();

    private TaskHeartbeatApplicationEvent() {
    }

    public TaskHeartbeatApplicationEvent(List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds) {
        super(TaskCoordinatorMessageRoute.HEARTBEAT_EVENTS);

        this.finishedTaskExecutionIds = List.copyOf(finishedTaskExecutionIds);
        this.runningTaskExecutionIds = List.copyOf(runningTaskExecutionIds);
    }

    /**
     * Returns the ids of the task executions the worker finished since its previous heartbeat.
     */
    public List<Long> getFinishedTaskExecutionIds() {
        return List.copyOf(finishedTaskExecutionIds);
    }

    /**
     * Returns the ids of the task executions the worker was running when the event was created.
     */
    public List<Long> getRunningTaskExecutionIds() {
        return List.copyOf(runningTaskExecutionIds);
    }

    @Override
    public String toString() {
        return "TaskHeartbeatApplicationEvent{" +
            "runningTaskExecutionIds=" + runningTaskExecutionIds +
            ", finishedTaskExecutionIds=" + finishedTaskExecutionIds +
            ", createdDate=" + createDate +
            ", route=" + route +
            "} ";
    }
}
