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

package com.bytechef.component.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.webhook.trigger.WebhookAutoRespondTrigger;
import com.bytechef.component.webhook.trigger.WebhookAwaitWorkflowAndRespondTrigger;
import com.bytechef.component.webhook.trigger.WebhookValidateAndRespondTrigger;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

public class WebhookComponentHandlerTest {

    @Test
    public void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/webhook_v1.json", new WebhookComponentHandler().getDefinition());
    }

    @Test
    @Disabled
    public void testAutoRespondTrigger() {
        // TODO
    }

    @Test
    @Disabled
    public void testAwaitWorkflowAndRespondTrigger() {
        // TODO
    }

    @Test
    @Disabled
    public void testValidateAndRespondTrigger() {
        // TODO
    }

    @Test
    void testWebhookDeliveryId() {
        for (TriggerDefinition triggerDefinition : List.of(
            WebhookAutoRespondTrigger.TRIGGER_DEFINITION, WebhookValidateAndRespondTrigger.TRIGGER_DEFINITION)) {

            WebhookDeliveryId webhookDeliveryId = WebhookDeliveryId.headerNamedBy("deliveryIdHeader");

            assertEquals(Optional.of(webhookDeliveryId), triggerDefinition.getWebhookDeliveryId());

            Property property = findProperty(triggerDefinition, webhookDeliveryId.name())
                .orElseThrow();

            assertEquals(false, property.getRequired());
            assertEquals(true, property.getAdvancedOption());
        }
    }

    @Test
    void testAwaitWorkflowAndRespondHasNoDeliveryId() {
        TriggerDefinition triggerDefinition = WebhookAwaitWorkflowAndRespondTrigger.TRIGGER_DEFINITION;

        assertEquals(Optional.empty(), triggerDefinition.getWebhookDeliveryId());
        assertEquals(Optional.empty(), findProperty(triggerDefinition, "deliveryIdHeader"));
    }

    private static Optional<Property> findProperty(TriggerDefinition triggerDefinition, String name) {
        for (Property property : triggerDefinition.getProperties()) {
            if (name.equals(property.getName())) {
                return Optional.of(property);
            }
        }

        return Optional.empty();
    }
}
