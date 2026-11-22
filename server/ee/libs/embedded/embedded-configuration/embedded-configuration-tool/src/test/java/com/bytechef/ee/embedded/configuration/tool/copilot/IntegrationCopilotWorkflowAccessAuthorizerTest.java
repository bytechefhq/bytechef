/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer.WorkflowAccessScope;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationCopilotWorkflowAccessAuthorizerTest {

    private final IntegrationWorkflowFacade integrationWorkflowFacade = mock(IntegrationWorkflowFacade.class);
    private final IntegrationCopilotWorkflowAccessAuthorizer authorizer =
        new IntegrationCopilotWorkflowAccessAuthorizer(integrationWorkflowFacade);

    @Test
    void testAuthorizeReadsTheWorkflowThroughTheFacade() {
        assertThat(authorizer.authorize("wf1", true)).isEqualTo(WorkflowAccessScope.NONE);

        verify(integrationWorkflowFacade).getIntegrationWorkflow("wf1");
    }

    @Test
    void testAuthorizePropagatesADenial() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf1")).thenThrow(new AccessDeniedException("denied"));

        assertThatThrownBy(() -> authorizer.authorize("wf1", false))
            .isInstanceOf(AccessDeniedException.class);
    }
}
