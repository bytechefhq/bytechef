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

package com.bytechef.component.rocketchat;

import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.DOWNLOAD_ATTACHMENTS;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.ROCKETCHAT;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.rocketchat.action.RocketchatCreateChannelAction;
import com.bytechef.component.rocketchat.action.RocketchatSendChannelMessageAction;
import com.bytechef.component.rocketchat.action.RocketchatSendDirectMessageAction;
import com.bytechef.component.rocketchat.cluster.RocketchatApprovalChannel;
import com.bytechef.component.rocketchat.connection.RocketchatConnection;
import com.bytechef.component.rocketchat.trigger.RocketchatNewMessageTrigger;
import com.google.auto.service.AutoService;
import java.util.Map;

/**
 * @author Marija Horvat
 */
@AutoService(ComponentHandler.class)
public class RocketchatComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component(ROCKETCHAT)
        .title("Rocket.Chat")
        .description(
            "Rocket.Chat is a communication platform that enables team collaboration through messaging, " +
                "audio/video calls, and integrations, all customizable and self-hostable.")
        .customAction(true)
        .customActionHelp("", "https://developer.rocket.chat/apidocs")
        .icon("path:assets/rocketchat.svg")
        .categories(ComponentCategory.COMMUNICATION)
        .connection(RocketchatConnection.CONNECTION_DEFINITION)
        .actions(
            RocketchatSendDirectMessageAction.ACTION_DEFINITION,
            RocketchatSendChannelMessageAction.ACTION_DEFINITION,
            RocketchatCreateChannelAction.ACTION_DEFINITION)
        .triggers(RocketchatNewMessageTrigger.TRIGGER_DEFINITION)
        .clusterElements(
            RocketchatApprovalChannel.CLUSTER_ELEMENT_DEFINITION,
            tool(RocketchatSendDirectMessageAction.ACTION_DEFINITION),
            tool(RocketchatSendChannelMessageAction.ACTION_DEFINITION),
            tool(RocketchatCreateChannelAction.ACTION_DEFINITION))
        .agentChannels(
            agentChannel(
                ROCKETCHAT, RocketchatNewMessageTrigger.TRIGGER_DEFINITION,
                RocketchatSendChannelMessageAction.ACTION_DEFINITION)
                    .title("Rocket.Chat")
                    .triggerParameters(Map.of(DOWNLOAD_ATTACHMENTS, true))
                    .approvalChannel(ROCKETCHAT))
        .version(1);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
