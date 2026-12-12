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

package com.bytechef.component.slack.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.THREAD_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.slack.constant.SlackConstants.ERROR;
import static com.bytechef.component.slack.constant.SlackConstants.OK;
import static com.bytechef.component.slack.constant.SlackConstants.THREAD_TS;
import static com.bytechef.component.slack.constant.SlackConstants.TYPING_INDICATOR;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class SlackTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(90);

    public static final ClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description("Shows that the assistant is working in a Slack assistant thread.")
            .type(TYPING_INDICATORS)
            .properties(
                string(CONVERSATION_ID)
                    .label("Channel ID")
                    .description("ID of the channel of the thread.")
                    .required(true),
                string(THREAD_ID)
                    .label("Thread Timestamp")
                    .description("Timestamp of the thread. Slack shows no status outside assistant threads.")
                    .required(false))
            .object(() -> SlackTypingIndicator::apply);

    private SlackTypingIndicator() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static @Nullable Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        String threadTs = inputParameters.getString(THREAD_ID);

        if (threadTs == null || threadTs.isBlank()) {
            return null;
        }

        Map<String, Object> response = context.http(http -> http.post("/assistant.threads.setStatus"))
            .body(
                Http.Body.of(
                    "channel_id", inputParameters.getRequiredString(CONVERSATION_ID), THREAD_TS, threadTs, "status",
                    "is thinking..."))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (Boolean.TRUE.equals(response.get(OK))) {
            return REFRESH_INTERVAL;
        }

        context.log(log -> log.debug("Slack shows no status in this thread: {}", response.get(ERROR)));

        return null;
    }
}
