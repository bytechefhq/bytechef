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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * @generated
 */
public class StripeComponentHandlerTest extends AbstractStripeComponentHandlerTest {

    @Test
    void testGeneratedWriteActionsSendTheIdempotencyKey() {
        StripeComponentHandler stripeComponentHandler = new StripeComponentHandler();

        ComponentDefinition componentDefinition = stripeComponentHandler.getDefinition();

        Map<String, Object> idempotencyKeyHeaders = new TreeMap<>();

        for (ActionDefinition actionDefinition : componentDefinition.getActions()) {
            Map<String, Object> metadata = actionDefinition.getMetadata();

            if (actionDefinition.getPerform()
                .isEmpty()) {

                idempotencyKeyHeaders.put(
                    actionDefinition.getName(), String.valueOf(metadata.get("idempotencyKeyHeader")));
            }
        }

        assertEquals(
            Map.of(
                "createCustomer", "Idempotency-Key", "createInvoice", "Idempotency-Key", "createPayout",
                "Idempotency-Key"),
            idempotencyKeyHeaders);
    }
}
