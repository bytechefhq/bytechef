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

package com.bytechef.component.microsoft.teams.bot;

import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.MICROSOFT_TEAMS_BOT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPING_INDICATOR;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.microsoft.teams.bot.action.MicrosoftTeamsBotSendMessageAction;
import com.bytechef.component.microsoft.teams.bot.cluster.MicrosoftTeamsBotApprovalChannel;
import com.bytechef.component.microsoft.teams.bot.cluster.MicrosoftTeamsBotTypingIndicator;
import com.bytechef.component.microsoft.teams.bot.connection.MicrosoftTeamsBotConnection;
import com.bytechef.component.microsoft.teams.bot.trigger.MicrosoftTeamsBotNewMessageTrigger;
import com.google.auto.service.AutoService;

/**
 * @author Ivica Cardic
 */
@AutoService(ComponentHandler.class)
public class MicrosoftTeamsBotComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component(MICROSOFT_TEAMS_BOT)
        .title("Microsoft Teams Bot")
        .description("Receive and answer Microsoft Teams messages as your own Azure bot, in chats and in channels.")
        .icon("path:assets/microsoft-teams-bot.svg")
        .categories(ComponentCategory.COMMUNICATION)
        .connection(MicrosoftTeamsBotConnection.CONNECTION_DEFINITION)
        .actions(MicrosoftTeamsBotSendMessageAction.ACTION_DEFINITION)
        .clusterElements(
            MicrosoftTeamsBotApprovalChannel.CLUSTER_ELEMENT_DEFINITION,
            MicrosoftTeamsBotTypingIndicator.CLUSTER_ELEMENT_DEFINITION,
            tool(MicrosoftTeamsBotSendMessageAction.ACTION_DEFINITION))
        .triggers(MicrosoftTeamsBotNewMessageTrigger.TRIGGER_DEFINITION)
        .agentChannels(
            agentChannel(
                MICROSOFT_TEAMS_BOT, MicrosoftTeamsBotNewMessageTrigger.TRIGGER_DEFINITION,
                MicrosoftTeamsBotSendMessageAction.ACTION_DEFINITION)
                    .title("Microsoft Teams Bot")
                    .approvalChannel(MICROSOFT_TEAMS_BOT)
                    .typingIndicator(TYPING_INDICATOR))
        .version(1);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
