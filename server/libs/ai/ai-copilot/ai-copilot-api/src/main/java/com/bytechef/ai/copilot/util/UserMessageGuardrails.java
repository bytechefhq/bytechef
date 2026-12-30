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

package com.bytechef.ai.copilot.util;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.bytechef.platform.ai.guardrails.RunGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import java.util.ArrayList;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public final class UserMessageGuardrails {

    private UserMessageGuardrails() {
    }

    public static RunAgentInput check(
        RunAgentInput input, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        List<BaseMessage> messages = input.messages();

        if (workspaceGuardrailsProviders.isEmpty() || messages == null) {
            return input;
        }

        int lastUserMessageIndex = getLastUserMessageIndex(messages);
        List<BaseMessage> checkedMessages = new ArrayList<>();

        for (int index = 0; index < messages.size(); index++) {
            BaseMessage message = messages.get(index);

            checkedMessages.add(
                message instanceof UserMessage userMessage && userMessage.getContent() != null
                    ? checkMessage(userMessage, index == lastUserMessageIndex, workspaceGuardrailsProviders) : message);
        }

        return new RunAgentInput(
            input.threadId(), input.runId(), input.state(), checkedMessages, input.tools(), input.context(),
            input.forwardedProps());
    }

    private static UserMessage checkMessage(
        UserMessage userMessage, boolean newMessage, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        String content = userMessage.getContent();

        String checkedContent = newMessage
            ? RunGuardrails.checkUserText(workspaceGuardrailsProviders, content)
            : RunGuardrails.maskUserText(workspaceGuardrailsProviders, content);

        if (checkedContent.equals(content)) {
            return userMessage;
        }

        UserMessage checkedUserMessage = new UserMessage();

        checkedUserMessage.setContent(checkedContent);
        checkedUserMessage.setId(userMessage.getId());
        checkedUserMessage.setName(userMessage.getName());

        return checkedUserMessage;
    }

    private static int getLastUserMessageIndex(List<BaseMessage> messages) {
        for (int index = messages.size() - 1; index >= 0; index--) {
            if (messages.get(index) instanceof UserMessage) {
                return index;
            }
        }

        return -1;
    }
}
