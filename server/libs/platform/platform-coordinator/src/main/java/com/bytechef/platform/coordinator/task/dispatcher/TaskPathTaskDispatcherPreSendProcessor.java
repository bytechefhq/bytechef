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

package com.bytechef.platform.coordinator.task.dispatcher;

import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.apache.commons.lang3.Validate;

/**
 * Tells a Spring Agent inside a loop, a condition or another dispatcher where in the job it runs. The worker finds the
 * agents that already finished by it, also after a restart has given the task and everything around it new ids.
 *
 * @author Ivica Cardic
 */
public class TaskPathTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

    private static final String SPRING_AGENT_TYPE_PREFIX = "springAgent/";

    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public TaskPathTaskDispatcherPreSendProcessor(TaskExecutionService taskExecutionService) {
        this.taskExecutionService = taskExecutionService;
    }

    @Override
    public TaskExecution process(TaskExecution taskExecution) {
        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");

        String taskPath = taskExecutionService.getTaskPath(taskExecutionId);

        taskExecution.putMetadata(MetadataConstants.TASK_PATH, taskPath);

        // also saved, because the retry of a task whose worker died is created from the stored task execution

        TaskExecution storedTaskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        storedTaskExecution.putMetadata(MetadataConstants.TASK_PATH, taskPath);

        taskExecutionService.update(storedTaskExecution);

        return taskExecution;
    }

    @Override
    public boolean canProcess(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();
        String type = taskExecution.getType();

        return taskExecution.getParentId() != null && type.startsWith(SPRING_AGENT_TYPE_PREFIX) &&
            !metadata.containsKey(MetadataConstants.TASK_PATH);
    }
}
