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

package com.bytechef.component.twilio.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE_ID;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.twilio.constant.TwilioConstants.TYPING_INDICATOR;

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
public class TwilioWhatsAppTypingIndicator {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(20);

    public static final ClusterElementDefinition<TypingIndicatorFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<TypingIndicatorFunction>clusterElement(TYPING_INDICATOR)
            .title("Typing Indicator")
            .description(
                "Shows that an answer to a WhatsApp message is being written. WhatsApp also marks the message as read.")
            .type(TYPING_INDICATORS)
            .properties(
                string(MESSAGE_ID)
                    .label("Message SID")
                    .description("SID of the received message.")
                    .required(true))
            .object(() -> TwilioWhatsAppTypingIndicator::apply);

    private TwilioWhatsAppTypingIndicator() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Duration apply(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        context.http(http -> http.post("https://messaging.twilio.com/v3/Indicators/Typing.json"))
            .body(Http.Body.of(MESSAGE_ID, inputParameters.getRequiredString(MESSAGE_ID), "channel", "WHATSAPP"))
            .execute();

        return REFRESH_INTERVAL;
    }
}
