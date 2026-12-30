/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.workflow.EmbeddedWorkflowAccessor;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public final class IntegrationEmbeddedWorkflowAccessor implements EmbeddedWorkflowAccessor {

    private final IntegrationWorkflowService integrationWorkflowService;

    IntegrationEmbeddedWorkflowAccessor(IntegrationWorkflowService integrationWorkflowService) {
        this.integrationWorkflowService = integrationWorkflowService;
    }

    @Override
    public boolean isEmbeddedWorkflow(String workflowId) {
        Optional<IntegrationWorkflow> integrationWorkflowOptional =
            integrationWorkflowService.fetchWorkflowIntegrationWorkflow(workflowId);

        return integrationWorkflowOptional.isPresent();
    }
}
