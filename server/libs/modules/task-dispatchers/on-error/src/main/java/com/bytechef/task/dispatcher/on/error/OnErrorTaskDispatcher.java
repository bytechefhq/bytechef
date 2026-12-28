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

package com.bytechef.task.dispatcher.on.error;

import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.ERROR;
import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.MAIN_BRANCH;
import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.MESSAGE;
import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.ON_ERROR;
import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.ON_ERROR_BRANCH;
import static com.bytechef.task.dispatcher.on.error.constants.OnErrorTaskDispatcherConstants.STACK_TRACE;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolver;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.IdempotencyKeys;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.Validate;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.core.type.TypeReference;

/**
 * @author Matija Petanjek
 */
public class OnErrorTaskDispatcher implements TaskDispatcher<TaskExecution>, TaskDispatcherResolver {

    private final ContextService contextService;
    private final Evaluator evaluator;
    private final ApplicationEventPublisher eventPublisher;
    private final TaskDispatcher<? super Task> taskDispatcher;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;

    @SuppressFBWarnings("EI")
    public OnErrorTaskDispatcher(
        ContextService contextService, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        TaskDispatcher taskDispatcher, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        this.contextService = contextService;
        this.evaluator = evaluator;
        this.eventPublisher = eventPublisher;
        this.taskDispatcher = taskDispatcher;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
    }

    @Override
    public void dispatch(TaskExecution taskExecution) {
        taskExecution.setStartDate(Instant.now());
        taskExecution.setStatus(TaskExecution.Status.STARTED);

        taskExecution = taskExecutionService.update(taskExecution);

        String branch = taskExecution.getError() == null ? MAIN_BRANCH : ON_ERROR_BRANCH;

        List<WorkflowTask> subWorkflowTasks = getSubWorkflowTasks(taskExecution, branch);

        if (!subWorkflowTasks.isEmpty()) {
            WorkflowTask subWorkflowTask = subWorkflowTasks.get(0);

            TaskExecution subTaskExecution = TaskExecution.builder()
                .idempotencyKey(
                    IdempotencyKeys.step(
                        taskExecution.getIdempotencyKey(), subWorkflowTask.getName(), 1, branch))
                .jobId(taskExecution.getJobId())
                .maxRetries(subWorkflowTask.getMaxRetries())
                .parentId(taskExecution.getId())
                .priority(taskExecution.getPriority())
                .taskNumber(1)
                .workflowTask(subWorkflowTask)
                .build();

            long id = Validate.notNull(taskExecution.getId(), "id");

            Map<String, Object> context = new HashMap<>(
                taskFileStorage.readContextValue(contextService.peek(id, Context.Classname.TASK_EXECUTION)));

            ExecutionError error = taskExecution.getError();

            if (error != null) {
                Map<String, Object> errorMap = new HashMap<>();

                errorMap.put(MESSAGE, error.getMessage());
                errorMap.put(STACK_TRACE, error.getStackTrace());

                WorkflowTask onErrorWorkflowTask = taskExecution.getWorkflowTask();

                context.put(onErrorWorkflowTask.getName(), Map.of(ERROR, errorMap));

                contextService.push(
                    id, Context.Classname.TASK_EXECUTION,
                    taskFileStorage.storeContextValue(id, Context.Classname.TASK_EXECUTION, context));
            }

            subTaskExecution.evaluate(context, evaluator);

            subTaskExecution = taskExecutionService.create(subTaskExecution);

            contextService.push(
                Validate.notNull(subTaskExecution.getId(), "id"), Context.Classname.TASK_EXECUTION,
                taskFileStorage.storeContextValue(
                    Validate.notNull(subTaskExecution.getId(), "id"), Context.Classname.TASK_EXECUTION, context));

            taskDispatcher.dispatch(subTaskExecution);
        } else {
            taskExecution.setStartDate(Instant.now());
            taskExecution.setEndDate(Instant.now());
            taskExecution.setExecutionTime(0);

            eventPublisher.publishEvent(new TaskExecutionCompleteEvent(taskExecution));
        }

    }

    private static List<WorkflowTask> getSubWorkflowTasks(TaskExecution taskExecution, String branch) {
        return MapUtils
            .getList(
                taskExecution.getParameters(), branch, new TypeReference<Map<String, ?>>() {}, List.of())
            .stream()
            .map(WorkflowTask::new)
            .toList();
    }

    @Override
    public TaskDispatcher<? extends Task> resolve(Task task) {
        if (Objects.equals(task.getType(), ON_ERROR + "/v1")) {
            return this;
        }

        return null;
    }
}
