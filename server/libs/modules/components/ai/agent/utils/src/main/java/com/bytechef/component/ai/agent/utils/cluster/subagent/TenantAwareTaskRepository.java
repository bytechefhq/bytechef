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

import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springaicommunity.agent.tools.task.repository.BackgroundTask;
import org.springaicommunity.agent.tools.task.repository.TaskRepository;

/**
 * @author Ivica Cardic
 */
public class TenantAwareTaskRepository implements TaskRepository {

    private final Map<String, BackgroundTask> backgroundTasks = new ConcurrentHashMap<>();
    private final ExecutorService executorService;

    @SuppressFBWarnings("EI")
    public TenantAwareTaskRepository(ExecutorService executorService) {
        this.executorService = executorService;
    }

    @Override
    public void clear() {
        backgroundTasks.clear();
    }

    @Override
    public BackgroundTask getTasks(String taskId) {
        BackgroundTask backgroundTask = backgroundTasks.get(taskId);

        if (backgroundTask == null) {
            return lostTask(taskId);
        }

        return backgroundTask;
    }

    @Override
    public BackgroundTask putTask(String taskId, Supplier<String> supplier) {
        String tenantId = TenantContext.getCurrentTenantId();

        AiUsageContext aiUsageContext = AiUsageContextHolder.fetchCurrent();
        ClusterElementCallRef callRef = ClusterElementCallScope.current();

        AgentStopSignal agentStopSignal = AgentStopSignal.fetchCurrent();

        CompletableFuture<String> resultFuture = new CompletableFuture<>();

        Future<?> execution = executorService.submit(
            () -> complete(
                resultFuture,
                () -> TenantContext.callWithTenantId(
                    tenantId,
                    () -> ClusterElementCallScope.callWith(
                        callRef,
                        () -> AgentStopSignal.callWith(
                            agentStopSignal, () -> callWithAiUsage(aiUsageContext, supplier))))));

        if (agentStopSignal != null) {
            Runnable stopListener = () -> stop(resultFuture, execution);

            agentStopSignal.addStopListener(stopListener);

            resultFuture.whenComplete((result, throwable) -> agentStopSignal.removeStopListener(stopListener));
        }

        BackgroundTask backgroundTask = new BackgroundTask(taskId, resultFuture);

        backgroundTasks.put(taskId, backgroundTask);

        return backgroundTask;
    }

    @Override
    public void removeTask(String taskId) {
        backgroundTasks.remove(taskId);
    }

    private static String callWithAiUsage(@Nullable AiUsageContext aiUsageContext, Supplier<String> supplier) {
        return aiUsageContext == null ? supplier.get() : AiUsageContextHolder.callWith(aiUsageContext, supplier);
    }

    @SuppressWarnings("PMD.AvoidCatchingThrowable")
    private static void complete(CompletableFuture<String> resultFuture, Callable<String> callable) {
        if (resultFuture.isDone()) {
            return;
        }

        try {
            resultFuture.complete(callable.call());
        } catch (Throwable throwable) {
            resultFuture.completeExceptionally(throwable);
        }
    }

    private static BackgroundTask lostTask(String taskId) {
        return new BackgroundTask(
            taskId,
            CompletableFuture.completedFuture(
                "Task '%s' is no longer available. Background tasks do not survive a restart, so re-issue the task if you still need its result."
                    .formatted(taskId)));
    }

    private static void stop(CompletableFuture<String> resultFuture, Future<?> execution) {
        resultFuture.completeExceptionally(
            new CancellationException(
                "The sub-agent was stopped, because the run that started it was stopped."));

        execution.cancel(true);
    }
}
