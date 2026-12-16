/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.callback;

import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.data.relational.core.mapping.event.BeforeConvertCallback;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Order(1)
@Component
@ConditionalOnEEVersion
public class IntegrationWorkflowCallback implements BeforeConvertCallback<IntegrationWorkflow> {

    @Override
    public IntegrationWorkflow onBeforeConvert(IntegrationWorkflow integrationWorkflow) {
        if (integrationWorkflow.getId() == null && integrationWorkflow.getUuid() == null) {
            integrationWorkflow.setUuid(UUID.randomUUID());
        }

        return integrationWorkflow;
    }
}
