/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;
import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class IntegrationCopilotWorkflowAccessAuthorizer implements CopilotWorkflowAccessAuthorizer {

    private final IntegrationWorkflowFacade integrationWorkflowFacade;

    @SuppressFBWarnings("EI")
    IntegrationCopilotWorkflowAccessAuthorizer(IntegrationWorkflowFacade integrationWorkflowFacade) {
        this.integrationWorkflowFacade = integrationWorkflowFacade;
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return EmbeddedCopilotWorkflowOwners.INTEGRATION;
    }

    @Override
    public WorkflowAccessScope authorize(String workflowId, boolean build) {
        integrationWorkflowFacade.getIntegrationWorkflow(workflowId);

        return WorkflowAccessScope.NONE;
    }

    @Override
    public boolean isRunWithoutWorkflowAllowed() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN);
    }
}
