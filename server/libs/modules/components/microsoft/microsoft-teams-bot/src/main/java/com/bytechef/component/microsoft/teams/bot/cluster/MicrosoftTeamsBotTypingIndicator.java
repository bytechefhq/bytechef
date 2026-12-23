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

package com.bytechef.component.microsoft.teams.bot.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.THREAD_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPE;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPING_INDICATOR;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotUtils;
import java.time.Duration;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(4);

    public static final ClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description("Shows that the bot is typing in a Microsoft Teams conversation.")
            .type(TYPING_INDICATORS)
            .properties(
                string(CONVERSATION_ID)
                    .label("Conversation ID")
                    .description("The conversation to show the typing indicator in.")
                    .required(true),
                string(THREAD_ID)
                    .label("Service URL")
                    .description("The Microsoft Teams address of the conversation.")
                    .required(true))
            .object(() -> MicrosoftTeamsBotTypingIndicator::apply);

    private MicrosoftTeamsBotTypingIndicator() {
    }

    private static Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        String activitiesUrl = MicrosoftTeamsBotUtils.getActivitiesUrl(
            inputParameters.getRequiredString(THREAD_ID), inputParameters.getRequiredString(CONVERSATION_ID), null);

        MicrosoftTeamsBotUtils.executeWithToken(
            () -> context.http(http -> http.post(activitiesUrl))
                .body(Http.Body.of(Map.of(TYPE, "typing")))
                .execute(),
            connectionParameters);

        return REFRESH_INTERVAL;
    }
}
