/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.platform.job.workspace.IntegrationWorkflowAccessor;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public final class IntegrationWorkflowAccessorImpl implements IntegrationWorkflowAccessor {

    private final IntegrationWorkflowService integrationWorkflowService;

    IntegrationWorkflowAccessorImpl(IntegrationWorkflowService integrationWorkflowService) {
        this.integrationWorkflowService = integrationWorkflowService;
    }

    @Override
    public boolean isIntegrationWorkflow(String workflowId) {
        Optional<IntegrationWorkflow> integrationWorkflowOptional =
            integrationWorkflowService.fetchWorkflowIntegrationWorkflow(workflowId);

        return integrationWorkflowOptional.isPresent();
    }
}
