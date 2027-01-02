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

package com.bytechef.component.webhook.trigger;

import static com.bytechef.component.definition.ComponentDsl.placeholder;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.webhook.constant.WebhookConstants.BODY;
import static com.bytechef.component.webhook.constant.WebhookConstants.DELIVERY_ID_HEADER;
import static com.bytechef.component.webhook.constant.WebhookConstants.HEADERS;
import static com.bytechef.component.webhook.constant.WebhookConstants.METHOD;
import static com.bytechef.component.webhook.constant.WebhookConstants.PARAMETERS;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.webhook.util.WebhookResponseUtils;
import com.bytechef.component.webhook.util.WebhookUtils;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class WebhookAutoRespondTrigger {

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("autoRespondWithHTTP200")
        .title("Auto Respond")
        .description(
            "The webhook trigger replies immediately to any incoming webhook request and then runs the workflow. By " +
                "default the reply is an empty HTTP 200 response; it can also be a redirect, JSON, raw text or no " +
                "data. The request is not validated.")
        .type(TriggerType.STATIC_WEBHOOK)
        .properties(WebhookResponseUtils.withResponseProperties(WebhookUtils.getDeliveryIdHeaderProperty()))
        .output(placeholder(Map.of(METHOD, "POST", HEADERS, Map.of(), PARAMETERS, Map.of(), BODY, Map.of())))
        .help("", "https://docs.bytechef.io/reference/components/webhook_v1#auto-respond")
        .webhookDeliveryId(WebhookDeliveryId.headerNamedBy(DELIVERY_ID_HEADER))
        .webhookRequest(WebhookUtils::getWebhookResult)
        .webhookResponse(WebhookResponseUtils::getWebhookResponse);
}
