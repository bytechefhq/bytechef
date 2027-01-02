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

package com.bytechef.component.telegram;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.telegram.trigger.TelegramNewMessageTrigger;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Monika Kušter
 */
class TelegramComponentHandlerTest {

    @Test
    void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/telegram_v1.json", new TelegramComponentHandler().getDefinition());
    }

    @Test
    void testWebhookDeliveryId() {
        assertEquals(
            Optional.of(WebhookDeliveryId.bodyProperty("update_id")),
            TelegramNewMessageTrigger.TRIGGER_DEFINITION.getWebhookDeliveryId());
    }
}
