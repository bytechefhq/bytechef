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

package com.bytechef.platform.ai.guardrails;

import com.bytechef.component.definition.Context;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public final class AgentGuardrails {

    private static final Logger log = LoggerFactory.getLogger(AgentGuardrails.class);

    private final AtomicReference<@Nullable GuardrailsException> failureReference = new AtomicReference<>();
    private final List<WorkspaceGuardrails> workspaceGuardrails;

    private AgentGuardrails(List<WorkspaceGuardrails> workspaceGuardrails) {
        this.workspaceGuardrails = workspaceGuardrails;
    }

    public static AgentGuardrails of(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, Context context) {

        PlatformType platformType = null;
        Long jobPrincipalId = null;
        String workflowId = null;

        if (context instanceof JobContextAware jobContextAware) {
            workflowId = jobContextAware.getWorkflowId();
        }

        if (context instanceof ActionContextAware actionContextAware) {
            platformType = actionContextAware.getPlatformType();
            jobPrincipalId = actionContextAware.getJobPrincipalId();
        }

        return of(workspaceGuardrailsProviders, platformType, jobPrincipalId, workflowId);
    }

    public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
        ChatModel guardedChatModel = chatModel;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            guardedChatModel = curWorkspaceGuardrails.guard(guardedChatModel, jsonResponse);
        }

        if (guardedChatModel == chatModel) {
            return chatModel;
        }

        return new FailureRecordingChatModel(guardedChatModel, failureReference::set);
    }

    public ToolCallback checkToolInput(ToolCallback toolCallback) {
        if (workspaceGuardrails.isEmpty()) {
            return toolCallback;
        }

        return new ToolInputCheckingToolCallback(toolCallback, workspaceGuardrails, false);
    }

    public ToolCallback propagateFailures(ToolCallback toolCallback) {
        return new GuardrailsFailurePropagatingToolCallback(toolCallback, failureReference);
    }

    public List<Message> checkUserMessages(List<Message> messages) {
        List<Message> checkedMessages = messages;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            checkedMessages = curWorkspaceGuardrails.checkUserMessages(checkedMessages);
        }

        return checkedMessages;
    }

    public String checkUserText(String text) {
        List<Message> messages = checkUserMessages(List.of(new UserMessage(text)));

        Message message = messages.getFirst();

        return Objects.requireNonNull(message.getText());
    }

    public BaseAdvisor guardMemory(BaseAdvisor memoryAdvisor) {
        BaseAdvisor guardedMemoryAdvisor = memoryAdvisor;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            if (curWorkspaceGuardrails.isMemoryRedacted()) {
                guardedMemoryAdvisor = new GuardedChatMemoryAdvisor(guardedMemoryAdvisor, curWorkspaceGuardrails);
            }
        }

        return guardedMemoryAdvisor;
    }

    private static AgentGuardrails of(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, @Nullable PlatformType platformType,
        @Nullable Long jobPrincipalId, @Nullable String workflowId) {

        try {
            return new AgentGuardrails(
                workspaceGuardrailsProviders.stream()
                    .map(
                        workspaceGuardrailsProvider -> workspaceGuardrailsProvider.getWorkspaceGuardrails(
                            platformType, jobPrincipalId, workflowId))
                    .flatMap(Optional::stream)
                    .toList());
        } catch (GuardrailsException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.error("The workspace guardrails could not be read", exception);

            throw new GuardrailsException("The workspace guardrails could not be read", exception);
        }
    }
}
