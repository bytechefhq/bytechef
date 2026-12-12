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

package com.bytechef.component.telegram;

import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static com.bytechef.component.telegram.constant.TelegramConstants.DOWNLOAD_ATTACHMENTS;
import static com.bytechef.component.telegram.constant.TelegramConstants.TELEGRAM;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT_MESSAGES_ONLY;
import static com.bytechef.component.telegram.constant.TelegramConstants.TYPING_INDICATOR;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.telegram.action.TelegramSendMediaAction;
import com.bytechef.component.telegram.action.TelegramSendMessageAction;
import com.bytechef.component.telegram.cluster.TelegramApprovalChannel;
import com.bytechef.component.telegram.cluster.TelegramTypingIndicator;
import com.bytechef.component.telegram.connection.TelegramConnection;
import com.bytechef.component.telegram.trigger.TelegramNewMessageTrigger;
import com.google.auto.service.AutoService;
import java.util.Map;

/**
 * @author Monika Kušter
 */
@AutoService(ComponentHandler.class)
public class TelegramComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component(TELEGRAM)
        .title("Telegram")
        .description(
            "Telegram is a cloud-based messaging platform that enables users to send messages, media, and files, and " +
                "supports automation and integrations through its API.")
        .icon("path:assets/telegram.svg")
        .categories(ComponentCategory.COMMUNICATION)
        .connection(TelegramConnection.CONNECTION_DEFINITION)
        .customAction(true)
        .customActionHelp("", "https://core.telegram.org/bots/api")
        .actions(
            TelegramSendMediaAction.ACTION_DEFINITION,
            TelegramSendMessageAction.ACTION_DEFINITION)
        .clusterElements(
            TelegramApprovalChannel.CLUSTER_ELEMENT_DEFINITION,
            TelegramTypingIndicator.CLUSTER_ELEMENT_DEFINITION,
            tool(TelegramSendMediaAction.ACTION_DEFINITION),
            tool(TelegramSendMessageAction.ACTION_DEFINITION))
        .triggers(TelegramNewMessageTrigger.TRIGGER_DEFINITION)
        .agentChannels(
            agentChannel(
                TELEGRAM, TelegramNewMessageTrigger.TRIGGER_DEFINITION,
                TelegramSendMessageAction.ACTION_DEFINITION)
                    .title("Telegram")
                    .triggerParameters(Map.of(DOWNLOAD_ATTACHMENTS, true, TEXT_MESSAGES_ONLY, true))
                    .approvalChannel(TELEGRAM)
                    .typingIndicator(TYPING_INDICATOR))
        .version(1);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
