/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationWorkflowAccessorTest {

    @Test
    void testOnlyWorkflowsOfAnIntegrationAreFound() {
        IntegrationWorkflowService integrationWorkflowService = mock(IntegrationWorkflowService.class);

        when(integrationWorkflowService.fetchWorkflowIntegrationWorkflow("integration-workflow"))
            .thenReturn(Optional.of(new IntegrationWorkflow()));
        when(integrationWorkflowService.fetchWorkflowIntegrationWorkflow("unknown")).thenReturn(Optional.empty());

        IntegrationWorkflowAccessorImpl integrationWorkflowAccessor =
            new IntegrationWorkflowAccessorImpl(integrationWorkflowService);

        assertThat(integrationWorkflowAccessor.isIntegrationWorkflow("integration-workflow")).isTrue();
        assertThat(integrationWorkflowAccessor.isIntegrationWorkflow("unknown")).isFalse();
    }
}
