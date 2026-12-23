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
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;

/**
 * Tells a Spring Agent where in the job it runs, and which jobs ran the same subflow before. The worker finds the
 * agents that already finished by it, also after a restart has given the task and everything around it new ids.
 *
 * @author Ivica Cardic
 */
public class TaskPathTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

    private static final String SPRING_AGENT_TYPE_PREFIX = "springAgent/";

    private final JobFacade jobFacade;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public TaskPathTaskDispatcherPreSendProcessor(JobFacade jobFacade, TaskExecutionService taskExecutionService) {
        this.jobFacade = jobFacade;
        this.taskExecutionService = taskExecutionService;
    }

    @Override
    public TaskExecution process(TaskExecution taskExecution) {
        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");

        String taskPath = taskExecutionService.getTaskPath(taskExecutionId);
        List<Long> earlierJobIds = jobFacade.getEarlierJobIds(Validate.notNull(taskExecution.getJobId(), "jobId"));

        putMetadata(taskExecution, taskPath, earlierJobIds);

        // also saved, because the retry of a task whose worker died is created from the stored task execution

        TaskExecution storedTaskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        putMetadata(storedTaskExecution, taskPath, earlierJobIds);

        taskExecutionService.update(storedTaskExecution);

        return taskExecution;
    }

    @Override
    public boolean canProcess(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();
        String type = taskExecution.getType();

        return type.startsWith(SPRING_AGENT_TYPE_PREFIX) && !metadata.containsKey(MetadataConstants.TASK_PATH);
    }

    private static void putMetadata(TaskExecution taskExecution, String taskPath, List<Long> earlierJobIds) {
        taskExecution.putMetadata(MetadataConstants.TASK_PATH, taskPath);

        if (!earlierJobIds.isEmpty()) {
            taskExecution.putMetadata(MetadataConstants.EARLIER_JOB_IDS, earlierJobIds);
        }
    }
}
