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

package com.bytechef.component.definition;

import static com.bytechef.component.definition.ComponentDsl.dynamicProperties;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.component.definition.ActionDefinition.PropertiesFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableDynamicPropertiesProperty;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookResponseFunction;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ComponentDslTest {

    private static final PropertiesFunction PROPERTIES_FUNCTION =
        (inputParameters, connectionParameters, lookupDependsOnPaths, context) -> List.of();

    @Test
    void testDynamicPropertiesDataSourceCarriesPropertiesFunction() {
        ModifiableDynamicPropertiesProperty dynamicPropertiesProperty =
            dynamicProperties("inputs", PROPERTIES_FUNCTION)
                .propertiesLookupDependsOn("workflowUuid");

        PropertiesDataSource<?> propertiesDataSource = dynamicPropertiesProperty.getDynamicPropertiesDataSource();

        assertSame(PROPERTIES_FUNCTION, propertiesDataSource.getProperties());
        assertEquals(List.of("workflowUuid"), propertiesDataSource.getPropertiesLookupDependsOn());
    }

    @Test
    void testDynamicPropertiesDataSourceWithoutLookupDependenciesHasEmptyDependencies() {
        ModifiableDynamicPropertiesProperty dynamicPropertiesProperty =
            dynamicProperties("inputs", PROPERTIES_FUNCTION);

        PropertiesDataSource<?> propertiesDataSource = dynamicPropertiesProperty.getDynamicPropertiesDataSource();

        assertEquals(List.of(), propertiesDataSource.getPropertiesLookupDependsOn());
    }

    @Test
    void testDynamicPropertiesRejectsNullPropertiesFunction() {
        NullPointerException exception = assertThrows(
            NullPointerException.class,
            () -> dynamicProperties("inputs", (PropertiesFunction) null));

        assertTrue(exception.getMessage()
            .contains("propertiesFunction"));
    }

    @Test
    @SuppressWarnings("deprecation")
    void testDeprecatedDynamicPropertiesKeepsPropertiesSetter() {
        ModifiableDynamicPropertiesProperty dynamicPropertiesProperty = dynamicProperties("inputs")
            .properties(PROPERTIES_FUNCTION);

        PropertiesDataSource<?> propertiesDataSource = dynamicPropertiesProperty.getDynamicPropertiesDataSource();

        assertSame(PROPERTIES_FUNCTION, propertiesDataSource.getProperties());
    }

    @Test
    @SuppressWarnings("deprecation")
    void testDeprecatedDynamicPropertiesWithoutPropertiesFunctionFailsOnRead() {
        ModifiableDynamicPropertiesProperty dynamicPropertiesProperty = dynamicProperties("inputs")
            .propertiesLookupDependsOn("workflowUuid");

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, dynamicPropertiesProperty::getDynamicPropertiesDataSource);

        assertTrue(exception.getMessage()
            .contains("inputs"));
    }

    @Test
    void testTriggerWebhookResponseDefaultsToEmpty() {
        assertEquals(Optional.empty(), trigger("t").getWebhookResponse());
    }

    @Test
    void testTriggerWebhookResponseIsCarried() {
        WebhookResponseFunction webhookResponseFunction = (inputParameters, context) -> null;

        Optional<WebhookResponseFunction> webhookResponse = trigger("t")
            .webhookResponse(webhookResponseFunction)
            .getWebhookResponse();

        assertSame(webhookResponseFunction, webhookResponse.orElseThrow());
    }

    @Test
    void testTriggerWebhookResponseTakesPartInEquals() {
        WebhookResponseFunction webhookResponseFunction = (inputParameters, context) -> null;

        assertNotEquals(trigger("t"), trigger("t").webhookResponse(webhookResponseFunction));
    }

    @Test
    void testWebhookDeliveryId() {
        assertEquals(
            new WebhookDeliveryId(WebhookDeliveryId.Source.BODY_PROPERTY, "id"), WebhookDeliveryId.bodyProperty("id"));
        assertEquals(
            new WebhookDeliveryId(WebhookDeliveryId.Source.HEADER, "X-Id"), WebhookDeliveryId.header("X-Id"));
        assertEquals(
            new WebhookDeliveryId(WebhookDeliveryId.Source.HEADER_NAMED_BY, "idHeader"),
            WebhookDeliveryId.headerNamedBy("idHeader"));

        assertThrows(IllegalArgumentException.class, () -> WebhookDeliveryId.bodyProperty(null));
        assertThrows(IllegalArgumentException.class, () -> WebhookDeliveryId.header(""));
        assertThrows(IllegalArgumentException.class, () -> WebhookDeliveryId.headerNamedBy("  "));
        assertThrows(IllegalArgumentException.class, () -> new WebhookDeliveryId(null, "id"));

        assertEquals(Optional.empty(), trigger("t").getWebhookDeliveryId());
        assertEquals(
            Optional.of(WebhookDeliveryId.header("X-Id")),
            trigger("t").webhookDeliveryId(WebhookDeliveryId.header("X-Id"))
                .getWebhookDeliveryId());
        assertNotEquals(trigger("t").webhookDeliveryId(WebhookDeliveryId.header("X-Id")), trigger("t"));
    }
}
