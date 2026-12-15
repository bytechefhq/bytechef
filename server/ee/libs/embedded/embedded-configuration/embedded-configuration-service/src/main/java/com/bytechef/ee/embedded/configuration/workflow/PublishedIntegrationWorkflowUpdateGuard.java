/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.exception.IntegrationWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public final class PublishedIntegrationWorkflowUpdateGuard implements WorkflowUpdateGuard {

    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;

    PublishedIntegrationWorkflowUpdateGuard(
        IntegrationService integrationService, IntegrationWorkflowService integrationWorkflowService) {

        this.integrationService = integrationService;
        this.integrationWorkflowService = integrationWorkflowService;
    }

    @Override
    public void checkUpdatable(String workflowId) {
        Optional<IntegrationWorkflow> integrationWorkflowOptional =
            integrationWorkflowService.fetchWorkflowIntegrationWorkflow(workflowId);

        if (integrationWorkflowOptional.isEmpty()) {
            return;
        }

        IntegrationWorkflow integrationWorkflow = integrationWorkflowOptional.get();

        Integration integration = integrationService.getIntegration(integrationWorkflow.getIntegrationId());

        int lastIntegrationVersion = integration.getLastIntegrationVersion();

        if (integrationWorkflow.getIntegrationVersion() != lastIntegrationVersion) {
            throw new ConfigurationException(
                "Workflow id=%s belongs to the published integration version v=%s and cannot be changed; change the workflow of the draft version v=%s instead"
                    .formatted(workflowId, integrationWorkflow.getIntegrationVersion(), lastIntegrationVersion),
                IntegrationWorkflowErrorType.PUBLISHED_WORKFLOW_READ_ONLY);
        }
    }
}
