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

package com.bytechef.component.infobip.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.DESTINATIONS;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.SENDER;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static com.bytechef.component.infobip.constant.InfobipConstants.TYPE;
import static com.bytechef.component.infobip.constant.InfobipConstants.TYPING_INDICATOR;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class InfobipWhatsAppTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(20);

    public static final ClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description("Shows that an answer to a WhatsApp message is being written.")
            .type(TYPING_INDICATORS)
            .properties(
                string(FROM)
                    .label("From")
                    .description("Registered WhatsApp sender number.")
                    .required(true),
                string(CONVERSATION_ID)
                    .label("To")
                    .description("Number of the person who sent the message.")
                    .required(true))
            .object(() -> InfobipWhatsAppTypingIndicator::apply);

    private InfobipWhatsAppTypingIndicator() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        Map<String, Object> event = Map.of(
            SENDER, inputParameters.getRequiredString(FROM),
            DESTINATIONS, List.of(Map.of(TO, inputParameters.getRequiredString(CONVERSATION_ID))),
            CONTENT, Map.of(TYPE, "TYPING_INDICATOR"));

        context.http(http -> http.post("/whatsapp/1/events"))
            .body(Http.Body.of("events", List.of(event)))
            .execute();

        return REFRESH_INTERVAL;
    }
}
