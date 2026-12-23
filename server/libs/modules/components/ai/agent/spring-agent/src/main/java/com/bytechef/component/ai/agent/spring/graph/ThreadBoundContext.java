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

import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.ai.util.ToolCallHolder.Recording;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * What the task's thread knows about the run. Members of a parallel group run on threads of their own, which need the
 * same tenant, environment, usage attribution, stop signal and recording of tool calls.
 *
 * @author Ivica Cardic
 */
public final class ThreadBoundContext {

    private final @Nullable AgentStopSignal agentStopSignal;
    private final @Nullable AiUsageContext aiUsageContext;
    private final @Nullable ClusterElementCallRef clusterElementCallRef;
    private final @Nullable Environment environment;
    private final String tenantId;
    private final Thread thread;
    private final @Nullable Recording toolCallRecording;

    private ThreadBoundContext() {
        this.agentStopSignal = AgentStopSignal.fetchCurrent();
        this.aiUsageContext = AiUsageContextHolder.fetchCurrent();
        this.clusterElementCallRef = ClusterElementCallScope.current();
        this.environment = EnvironmentContext.fetchCurrentEnvironment();
        this.tenantId = TenantContext.getCurrentTenantId();
        this.thread = Thread.currentThread();
        this.toolCallRecording = ToolCallHolder.fetchCurrent();
    }

    public static ThreadBoundContext capture() {
        return new ThreadBoundContext();
    }

    public <T> T call(Supplier<T> supplier) {
        if (thread.equals(Thread.currentThread())) {
            return supplier.get();
        }

        String previousTenantId = TenantContext.getCurrentTenantId();
        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();
        AiUsageContext previousAiUsageContext = AiUsageContextHolder.fetchCurrent();

        TenantContext.setCurrentTenantId(tenantId);
        restoreEnvironment(environment);
        AiUsageContextHolder.restore(aiUsageContext);

        try {
            return AgentStopSignal.callWith(
                agentStopSignal,
                () -> ClusterElementCallScope.callWith(
                    clusterElementCallRef, () -> ToolCallHolder.callWith(toolCallRecording, supplier)));
        } finally {
            AiUsageContextHolder.restore(previousAiUsageContext);
            restoreEnvironment(previousEnvironment);
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    private static void restoreEnvironment(@Nullable Environment environment) {
        if (environment == null) {
            EnvironmentContext.clear();
        } else {
            EnvironmentContext.set(environment);
        }
    }
}
