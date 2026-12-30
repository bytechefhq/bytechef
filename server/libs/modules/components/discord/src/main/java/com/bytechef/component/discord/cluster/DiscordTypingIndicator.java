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

package com.bytechef.component.discord.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.discord.constant.DiscordConstants.TYPING_INDICATOR;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import java.time.Duration;

/**
 * @author Ivica Cardic
 */
public class DiscordTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(8);

    public static final ModifiableClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description("Shows that the bot is typing in a Discord channel.")
            .type(TYPING_INDICATORS)
            .properties(
                string(CONVERSATION_ID)
                    .label("Channel ID")
                    .description("ID of the channel, thread or direct message.")
                    .required(true))
            .object(() -> DiscordTypingIndicator::apply);

    private DiscordTypingIndicator() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        String channelId = inputParameters.getRequiredString(CONVERSATION_ID);

        context.http(http -> http.post("/channels/" + channelId + "/typing"))
            .execute();

        return REFRESH_INTERVAL;
    }
}
