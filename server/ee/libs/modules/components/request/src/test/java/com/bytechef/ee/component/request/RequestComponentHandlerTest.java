/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.request;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.ee.component.request.trigger.RequestAutoRespondTrigger;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.Optional;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 * @version ee
 */
public class RequestComponentHandlerTest {

    @Test
    public void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/request_v1.json", new RequestComponentHandler().getDefinition());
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
    public void testWebhookDeliveryId() {
        assertEquals(
            Optional.of(WebhookDeliveryId.header("Idempotency-Key")),
            RequestAutoRespondTrigger.TRIGGER_DEFINITION.getWebhookDeliveryId());
    }
}
