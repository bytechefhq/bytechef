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

package com.bytechef.component.telegram.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT_ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.TYPING_INDICATOR;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import java.time.Duration;

/**
 * @author Ivica Cardic
 */
public class TelegramTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(4);

    public static final ClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description("Shows that the bot is typing in a Telegram chat.")
            .type(TYPING_INDICATORS)
            .properties(
                string(CONVERSATION_ID)
                    .label("Chat ID")
                    .description("Unique identifier of the chat.")
                    .required(true))
            .object(() -> TelegramTypingIndicator::apply);

    private TelegramTypingIndicator() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        context.http(http -> http.post("/sendChatAction"))
            .body(Http.Body.of(CHAT_ID, inputParameters.getRequiredString(CONVERSATION_ID), "action", "typing"))
            .execute();

        return REFRESH_INTERVAL;
    }
}
