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

package com.bytechef.component.stripe;

import static com.bytechef.component.definition.Authorization.AUTHORIZATION;
import static com.bytechef.component.definition.Authorization.TOKEN;
import static com.bytechef.component.definition.ComponentDsl.tool;

import com.bytechef.component.OpenApiComponentHandler;
import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableAuthorization;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableComponentDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.stripe.action.StripeCreateRefundAction;
import com.bytechef.component.stripe.action.StripeCreateSubscriptionAction;
import com.bytechef.component.stripe.action.StripeGetPaymentIntentAction;
import com.bytechef.component.stripe.action.StripeListRefundsAction;
import com.bytechef.component.stripe.action.StripeUpdateSubscriptionAction;
import com.bytechef.component.stripe.constant.StripeConstants;
import com.bytechef.component.stripe.trigger.StripeNewCustomerTrigger;
import com.bytechef.component.stripe.trigger.StripeNewInvoiceTrigger;
import com.google.auto.service.AutoService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Monika Kušter
 */
@AutoService(OpenApiComponentHandler.class)
public class StripeComponentHandler extends AbstractStripeComponentHandler {

    @Override
    public List<ModifiableActionDefinition> getCustomActions() {
        return List.of(
            StripeCreateRefundAction.ACTION_DEFINITION, StripeCreateSubscriptionAction.ACTION_DEFINITION,
            StripeGetPaymentIntentAction.ACTION_DEFINITION, StripeListRefundsAction.ACTION_DEFINITION,
            StripeUpdateSubscriptionAction.ACTION_DEFINITION);
    }

    @Override
    public List<ModifiableClusterElementDefinition<?>> getCustomClusterElements() {
        return List.of(
            tool(StripeCreateRefundAction.ACTION_DEFINITION),
            tool(StripeCreateSubscriptionAction.ACTION_DEFINITION),
            tool(StripeGetPaymentIntentAction.ACTION_DEFINITION),
            tool(StripeListRefundsAction.ACTION_DEFINITION),
            tool(StripeUpdateSubscriptionAction.ACTION_DEFINITION));
    }

    @Override
    public List<ModifiableTriggerDefinition> getTriggers() {
        return List.of(StripeNewCustomerTrigger.TRIGGER_DEFINITION, StripeNewInvoiceTrigger.TRIGGER_DEFINITION);
    }

    @Override
    public ModifiableActionDefinition modifyAction(ModifiableActionDefinition modifiableActionDefinition) {
        Map<String, Object> metadata = new HashMap<>(modifiableActionDefinition.getMetadata());

        if ("POST".equals(metadata.get("method"))) {
            metadata.put(IDEMPOTENCY_KEY_HEADER, StripeConstants.IDEMPOTENCY_KEY_HEADER);

            modifiableActionDefinition.metadata(metadata);
        }

        return modifiableActionDefinition;
    }

    @Override
    public ModifiableComponentDefinition modifyComponent(ModifiableComponentDefinition modifiableComponentDefinition) {
        return modifiableComponentDefinition
            .customAction(true)
            .customActionHelp("", "https://docs.stripe.com/api")
            .icon("path:assets/stripe.svg")
            .categories(ComponentCategory.PAYMENT_PROCESSING);
    }

    @Override
    public ModifiableConnectionDefinition modifyConnection(
        ModifiableConnectionDefinition modifiableConnectionDefinition) {

        List<? extends Authorization> authorizations = modifiableConnectionDefinition.getAuthorizations();

        if (!authorizations.isEmpty()) {
            ModifiableAuthorization modifiableAuthorization = (ModifiableAuthorization) authorizations.getFirst();

            modifiableAuthorization.apply((connectionParameters, context) -> ApplyResponse
                .ofHeaders(
                    Map.of(
                        "Content-Type", List.of("application/x-www-form-urlencoded"),
                        AUTHORIZATION, List.of("Bearer " + connectionParameters.getRequiredString(TOKEN)))));
        }

        return modifiableConnectionDefinition
            .help("", "https://docs.bytechef.io/reference/components/stripe_v1#connection-setup")
            .version(1);
    }
}
