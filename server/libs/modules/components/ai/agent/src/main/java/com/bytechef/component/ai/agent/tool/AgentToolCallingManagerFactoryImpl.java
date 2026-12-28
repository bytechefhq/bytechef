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

package com.bytechef.component.ai.agent.tool;

import com.bytechef.component.ai.agent.constant.AiAgentConstants;
import io.micrometer.observation.ObservationRegistry;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AgentToolCallingManagerFactoryImpl implements AgentToolCallingManagerFactory {

    private final ToolCallingManager defaultToolCallingManager;
    private final ObjectProvider<ObservationRegistry> observationRegistryProvider;
    private final ObjectProvider<ToolCallingObservationConvention> toolCallingObservationConventionProvider;
    private final ObjectProvider<ToolCallbackResolver> toolCallbackResolverProvider;
    private final ObjectProvider<ToolExecutionExceptionProcessor> toolExecutionExceptionProcessorProvider;

    public AgentToolCallingManagerFactoryImpl(
        ToolCallingManager defaultToolCallingManager, ObjectProvider<ObservationRegistry> observationRegistryProvider,
        ObjectProvider<ToolCallingObservationConvention> toolCallingObservationConventionProvider,
        ObjectProvider<ToolCallbackResolver> toolCallbackResolverProvider,
        ObjectProvider<ToolExecutionExceptionProcessor> toolExecutionExceptionProcessorProvider) {

        this.defaultToolCallingManager = defaultToolCallingManager;
        this.observationRegistryProvider = observationRegistryProvider;
        this.toolCallingObservationConventionProvider = toolCallingObservationConventionProvider;
        this.toolCallbackResolverProvider = toolCallbackResolverProvider;
        this.toolExecutionExceptionProcessorProvider = toolExecutionExceptionProcessorProvider;
    }

    @Override
    public ToolCallingManager create(@Nullable Integer maxToolCalls) {
        if (maxToolCalls == null) {
            return defaultToolCallingManager;
        }

        DefaultToolCallingManager.Builder builder = DefaultToolCallingManager.builder()
            .maxTotalToolCalls(
                Math.clamp(maxToolCalls, AiAgentConstants.MIN_TOOL_CALLS, AiAgentConstants.TOOL_CALLS_UPPER_LIMIT));

        observationRegistryProvider.ifUnique(builder::observationRegistry);
        toolCallbackResolverProvider.ifAvailable(builder::toolCallbackResolver);
        toolExecutionExceptionProcessorProvider.ifAvailable(builder::toolExecutionExceptionProcessor);

        DefaultToolCallingManager toolCallingManager = builder.build();

        toolCallingObservationConventionProvider.ifAvailable(toolCallingManager::setObservationConvention);

        return toolCallingManager;
    }
}
