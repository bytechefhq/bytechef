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

package com.bytechef.component.ai.agent.spring.graph;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallTarget;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Reports each run of an agent as a call of its cluster element, so the editor shows which agent is running, and the
 * tool calls of the agent are listed under it.
 *
 * @author Ivica Cardic
 */
public final class MemberRunObserver {

    private final @Nullable ClusterElementCallTarget clusterElementCallTarget;
    private final @Nullable ClusterElementCallRef enclosingCallRef;

    public MemberRunObserver(ActionContext context) {
        this.enclosingCallRef = ClusterElementCallScope.current();
        this.clusterElementCallTarget = ClusterElementCallTarget.of(context)
            .orElse(null);
    }

    /**
     * @param continued whether the run goes on after a pause, so it has been reported as started already
     */
    String observe(
        ClusterElement member, String runId, String input, boolean continued, Supplier<String> replySupplier) {

        if (clusterElementCallTarget == null) {
            return replySupplier.get();
        }

        ClusterElementCallRecorder recorder = clusterElementCallTarget.recorder();
        long jobId = clusterElementCallTarget.jobId();
        long taskExecutionId = clusterElementCallTarget.taskExecutionId();

        ClusterElementCallRef ref = new ClusterElementCallRef(
            createCallId(taskExecutionId, runId), member.getWorkflowNodeName());

        // a tool that waited for another agent is called again, as another call

        if (!continued || enclosingCallRef != null) {
            recorder.callStarted(
                jobId, taskExecutionId, ref, member.getComponentName(), null,
                enclosingCallRef == null ? null : enclosingCallRef.id(), input);
        }

        String reply;

        try {
            reply = ClusterElementCallScope.callWith(ref, replySupplier);
        } catch (MemberPausedException memberPausedException) {
            recorder.callSuspended(jobId, taskExecutionId, ref.id(), ref);

            throw memberPausedException;
        } catch (RuntimeException exception) {
            if (isStopped(exception)) {
                recorder.callDiscarded(jobId, taskExecutionId, ref);
            } else {
                Class<?> exceptionClass = exception.getClass();
                String message = exception.getMessage();

                recorder.callFailed(
                    jobId, taskExecutionId, ref, message == null ? exceptionClass.getSimpleName() : message);
            }

            throw exception;
        }

        recorder.callCompleted(jobId, taskExecutionId, ref, reply);

        return reply;
    }

    /**
     * The same after a pause, also on another worker. Each call of a Spring Agent that is a tool has its own ids.
     */
    private String createCallId(long taskExecutionId, String runId) {
        String text = taskExecutionId + ":" + (enclosingCallRef == null ? "" : enclosingCallRef.id() + ":") + runId;

        return String.valueOf(UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * An agent that loses a race is interrupted, which is not a failure.
     */
    private static boolean isStopped(Throwable throwable) {
        Thread currentThread = Thread.currentThread();

        if (currentThread.isInterrupted()) {
            return true;
        }

        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedException) {
                return true;
            }
        }

        return false;
    }
}
