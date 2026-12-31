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

package com.bytechef.ai.tool.advisor;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.ai.tool.rule.BuildingRuleContext;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
public class BuildingRulesAdvisor implements CallAdvisor, StreamAdvisor {

    private static final int ORDER = HIGHEST_PRECEDENCE + 500;

    private final BuildingRulePromptProvider buildingRulePromptProvider;

    @SuppressFBWarnings("EI")
    public BuildingRulesAdvisor(BuildingRulePromptProvider buildingRulePromptProvider) {
        this.buildingRulePromptProvider = buildingRulePromptProvider;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return callAdvisorChain.nextCall(addBuildingRules(chatClientRequest));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        return streamAdvisorChain.nextStream(addBuildingRules(chatClientRequest));
    }

    @Override
    public String getName() {
        return "BuildingRulesAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    private ChatClientRequest addBuildingRules(ChatClientRequest chatClientRequest) {
        Prompt prompt = chatClientRequest.prompt();

        BuildingRuleContext buildingRuleContext = toBuildingRuleContext(prompt);

        if (buildingRuleContext == null) {
            return chatClientRequest;
        }

        return buildingRulePromptProvider.fetchSubAgentPrompt(buildingRuleContext)
            .map(buildingRulesPrompt -> chatClientRequest.mutate()
                .prompt(new Prompt(addSection(prompt.getInstructions(), buildingRulesPrompt), prompt.getOptions()))
                .build())
            .orElse(chatClientRequest);
    }

    private static List<Message> addSection(List<Message> instructions, String buildingRulesPrompt) {
        List<Message> messages = new ArrayList<>(instructions);

        for (int index = messages.size() - 1; index >= 0; index--) {
            if (messages.get(index) instanceof SystemMessage systemMessage) {
                messages.set(
                    index,
                    systemMessage.mutate()
                        .text(systemMessage.getText() + "\n\n" + buildingRulesPrompt)
                        .build());

                return messages;
            }
        }

        messages.addFirst(new SystemMessage(buildingRulesPrompt));

        return messages;
    }

    private static @Nullable BuildingRuleContext toBuildingRuleContext(Prompt prompt) {
        if (NonPlatformUserAuthentication.isCurrent()) {
            return null;
        }

        Map<String, Object> context = prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions
            && toolCallingChatOptions.getToolContext() != null ? toolCallingChatOptions.getToolContext() : Map.of();

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.fromToolContext(
            new ToolContext(context));

        if (agentToolInvocationContext == null) {
            return null;
        }

        Long userId = agentToolInvocationContext.userId();

        if (userId == null && agentToolInvocationContext.authentication() != null) {
            return null;
        }

        return new BuildingRuleContext(
            agentToolInvocationContext.tenantId(), userId, agentToolInvocationContext.workspaceId(),
            context.get(ScopedToolContextKeys.TOOL_CONTEXT_WORKFLOW_ID_KEY) instanceof String workflowId
                ? workflowId : null);
    }
}
