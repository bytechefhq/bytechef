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

package com.bytechef.component.shopify;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.shopify.trigger.ShopifyNewCancelledOrderTrigger;
import com.bytechef.component.shopify.trigger.ShopifyNewOrderTrigger;
import com.bytechef.component.shopify.trigger.ShopifyNewPaidOrderTrigger;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Monika Domiter
 * @author Nikolina Spehar
 */
class ShopifyComponentHandlerTest {

    @Test
    void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/shopify_v1.json", new ShopifyComponentHandler().getDefinition());
    }

    @Test
    void testWebhookDeliveryId() {
        assertEquals(
            Optional.of(WebhookDeliveryId.header("X-Shopify-Webhook-Id")),
            ShopifyNewOrderTrigger.TRIGGER_DEFINITION.getWebhookDeliveryId());
        assertEquals(
            Optional.of(WebhookDeliveryId.header("X-Shopify-Webhook-Id")),
            ShopifyNewCancelledOrderTrigger.TRIGGER_DEFINITION.getWebhookDeliveryId());
        assertEquals(
            Optional.of(WebhookDeliveryId.header("X-Shopify-Webhook-Id")),
            ShopifyNewPaidOrderTrigger.TRIGGER_DEFINITION.getWebhookDeliveryId());
    }
}
