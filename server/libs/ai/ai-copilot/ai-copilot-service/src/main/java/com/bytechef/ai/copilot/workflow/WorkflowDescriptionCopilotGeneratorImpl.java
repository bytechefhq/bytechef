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

package com.bytechef.ai.copilot.workflow;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.CopilotGenerationException;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.PrincipalEnvironment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCopilot
@SuppressFBWarnings("EI")
public class WorkflowDescriptionCopilotGeneratorImpl implements WorkflowDescriptionCopilotGenerator {

    private final OverrideChatClientResolver overrideChatClientResolver;
    private final WorkflowService workflowService;
    private final WorkflowDescriptionPromptBuilder promptBuilder;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final List<WorkflowUpdateGuard> workflowUpdateGuards;

    public WorkflowDescriptionCopilotGeneratorImpl(
        OverrideChatClientResolver overrideChatClientResolver, WorkflowService workflowService,
        WorkflowDescriptionPromptBuilder promptBuilder, ObjectProvider<MeterRegistry> meterRegistryProvider,
        List<WorkflowUpdateGuard> workflowUpdateGuards) {

        this.overrideChatClientResolver = overrideChatClientResolver;
        this.workflowService = workflowService;
        this.promptBuilder = promptBuilder;
        this.meterRegistryProvider = meterRegistryProvider;
        this.workflowUpdateGuards = workflowUpdateGuards;
    }

    @Override
    public WorkflowDescriptionCopilotResult generate(WorkflowDescriptionCopilotRequest request) {
        for (WorkflowUpdateGuard workflowUpdateGuard : workflowUpdateGuards) {
            workflowUpdateGuard.checkAccessible(request.workflowId());
        }

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(request.environmentId());

        if (effectiveEnvironmentId != request.environmentId()) {
            request = request.withEnvironmentId(effectiveEnvironmentId);
        }

        ChatModel chatModel = resolveChatModel(request.environmentId());

        Workflow workflow = workflowService.getWorkflow(request.workflowId());

        String prompt = promptBuilder.build(workflow.getDefinition(), request.workflowNodeName());

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.agentId("workflow_description")
            .environmentId(request.environmentId())
            .userLogin(SecurityUtils.fetchCurrentUserLogin()
                .orElse(null))
            .workflowId(request.workflowId())
            .build();

        String value = clean(AiUsageContextHolder.callWith(aiUsageContext, () -> call(chatModel, prompt)));

        String scope = request.workflowNodeName() == null ? "workflow" : "node";

        if (value.isEmpty()) {
            record(scope, "empty");

            throw new CopilotGenerationException("The AI model returned no description; please try again.");
        }

        record(scope, "success");

        return new WorkflowDescriptionCopilotResult(value);
    }

    private ChatModel resolveChatModel(long environmentId) {
        int environment = Math.toIntExact(environmentId);

        ChatModel chatModel = overrideChatClientResolver.resolveDefaultChatModel(environment);

        if (chatModel == null) {
            throw ChatModelUnavailableException.noProviderEnabled(environment);
        }

        return chatModel;
    }

    private static String call(ChatModel chatModel, String promptText) {
        ChatResponse chatResponse = chatModel.call(new Prompt(promptText));

        Generation generation = Objects.requireNonNull(chatResponse.getResult(), "generation is required");

        return generation.getOutput()
            .getText();
    }

    private static String clean(@Nullable String text) {
        if (text == null) {
            return "";
        }

        return text.replaceAll("```[a-zA-Z]*", "")
            .strip();
    }

    private void record(String scope, String outcome) {
        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();

        if (meterRegistry == null) {
            return;
        }

        Counter.builder("bytechef_workflow_description_copilot_generate")
            .tag("scope", scope)
            .tag("outcome", outcome)
            .register(meterRegistry)
            .increment();
    }
}
