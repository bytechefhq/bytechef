/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.instance.accessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class IntegrationJobPrincipalAccessorTest {

    private static final long INTEGRATION_INSTANCE_ID = 1;
    private static final String WORKFLOW_UUID = "workflowUuid";

    @Mock
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Mock
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Mock
    private IntegrationInstanceService integrationInstanceService;

    @Mock
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Mock
    private IntegrationService integrationService;

    @Mock
    private IntegrationWorkflowService integrationWorkflowService;

    @Mock
    private WorkflowService workflowService;

    @Test
    void testIsWorkflowEnabledWhenEmbeddedIsEnabled() {
        IntegrationInstance integrationInstance = mock(IntegrationInstance.class);

        when(integrationInstance.getIntegrationInstanceConfigurationId()).thenReturn(2L);
        when(integrationInstanceService.getIntegrationInstance(INTEGRATION_INSTANCE_ID))
            .thenReturn(integrationInstance);
        when(integrationInstanceConfigurationService.isIntegrationInstanceConfigurationEnabled(2L)).thenReturn(true);
        when(integrationInstanceConfigurationWorkflowService.isIntegrationInstanceWorkflowEnabled(anyLong(), any()))
            .thenReturn(true);

        assertThat(createAccessor(true).isWorkflowEnabled(INTEGRATION_INSTANCE_ID, WORKFLOW_UUID)).isTrue();
    }

    @Test
    void testIsWorkflowEnabledIsFalseWhenEmbeddedIsDisabled() {
        assertThat(createAccessor(false).isWorkflowEnabled(INTEGRATION_INSTANCE_ID, WORKFLOW_UUID)).isFalse();
    }

    private IntegrationJobPrincipalAccessor createAccessor(boolean embeddedEnabled) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        embedded.setEnabled(embeddedEnabled);

        return new IntegrationJobPrincipalAccessor(
            applicationProperties, integrationInstanceConfigurationService,
            integrationInstanceConfigurationWorkflowService, integrationInstanceService,
            integrationInstanceWorkflowService, integrationService, integrationWorkflowService, workflowService);
    }
}
