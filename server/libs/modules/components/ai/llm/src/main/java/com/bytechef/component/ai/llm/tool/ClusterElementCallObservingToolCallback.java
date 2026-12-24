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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.Context;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
public class ClusterElementCallObservingToolCallback implements DelegatingToolCallback {

    private final String componentName;
    private final ToolCallback delegate;
    private final long jobId;
    private final ClusterElementCallRecorder recorder;
    private final BooleanSupplier suspendDeferredSupplier;
    private final Supplier<@Nullable Suspend> suspendSupplier;
    private final long taskExecutionId;
    private final String workflowNodeName;

    @SuppressFBWarnings("EI2")
    public ClusterElementCallObservingToolCallback(
        ToolCallback delegate, String workflowNodeName, String componentName, long jobId, long taskExecutionId,
        ClusterElementCallRecorder recorder, Supplier<@Nullable Suspend> suspendSupplier) {

        this(
            delegate, workflowNodeName, componentName, jobId, taskExecutionId, recorder, suspendSupplier, () -> false);
    }

    private ClusterElementCallObservingToolCallback(
        ToolCallback delegate, String workflowNodeName, String componentName, long jobId, long taskExecutionId,
        ClusterElementCallRecorder recorder, Supplier<@Nullable Suspend> suspendSupplier,
        BooleanSupplier suspendDeferredSupplier) {

        this.componentName = componentName;
        this.delegate = delegate;
        this.jobId = jobId;
        this.recorder = recorder;
        this.suspendDeferredSupplier = suspendDeferredSupplier;
        this.suspendSupplier = suspendSupplier;
        this.taskExecutionId = taskExecutionId;
        this.workflowNodeName = workflowNodeName;
    }

    public static List<ToolCallback> wrap(
        List<ToolCallback> toolCallbacks, String workflowNodeName, String componentName,
        Context context) {
        if (!(context instanceof ActionContextAware actionContextAware)) {
            return toolCallbacks;
        }

        Long jobId = actionContextAware.getJobId();
        Long taskExecutionId = actionContextAware.getTaskExecutionId();

        if (jobId == null || taskExecutionId == null) {
            return toolCallbacks;
        }

        ClusterElementCallRecorder recorder = ClusterElementCallRecorder.getInstance();

        return toolCallbacks.stream()
            .map(toolCallback -> (ToolCallback) new ClusterElementCallObservingToolCallback(
                toolCallback, workflowNodeName, componentName, jobId, taskExecutionId, recorder,
                actionContextAware::getSuspend, actionContextAware::isSuspendDeferred))
            .toList();
    }

    @Override
    public String call(String toolInput) {
        return observe(toolInput, () -> delegate.call(toolInput));
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return observe(toolInput, () -> delegate.call(toolInput, toolContext));
    }

    @Override
    public ToolCallback getDelegate() {
        return delegate;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    private String observe(String toolInput, Supplier<String> call) {
        ClusterElementCallRef parent = ClusterElementCallScope.current();
        ToolDefinition toolDefinition = delegate.getToolDefinition();

        ClusterElementCallRef ref = recorder.callStarted(
            jobId, taskExecutionId, workflowNodeName, componentName, toolDefinition.name(),
            parent == null ? null : parent.id(), toolInput);

        String result;

        try {
            result = ClusterElementCallScope.callWith(ref, call);
        } catch (RuntimeException exception) {
            recorder.claimFailure(taskExecutionId, exception);

            Class<?> exceptionClass = exception.getClass();
            String message = exception.getMessage();

            recorder.callFailed(
                jobId, taskExecutionId, ref, message == null ? exceptionClass.getSimpleName() : message);

            throw exception;
        }

        Suspend suspend = suspendSupplier.get();

        if (ToolSuspension.isDeferredToolResult(result) &&
            (suspendDeferredSupplier.getAsBoolean() || ToolSuspension.isSubflowBatch(suspend))) {
            recorder.callDiscarded(jobId, taskExecutionId, ref);

            return result;
        }

        String suspendedToolResult = findSuspendedToolResult(result, suspend);

        if (suspendedToolResult == null) {
            recorder.callCompleted(jobId, taskExecutionId, ref, result);
        } else {
            recorder.callSuspended(jobId, taskExecutionId, suspendedToolResult, ref);
        }

        return result;
    }

    private static @Nullable String findSuspendedToolResult(@Nullable String result, @Nullable Suspend suspend) {
        for (String suspendedToolResult : ToolSuspension.getSuspendedToolResults(suspend)) {
            if (ToolSuspension.isSuspendedToolResult(result, suspendedToolResult)) {
                return suspendedToolResult;
            }
        }

        return null;
    }
}
