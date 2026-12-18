/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.instance.accessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationJobPrincipalAccessorTest {

    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private IntegrationInstanceService integrationInstanceService;
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;
    private IntegrationWorkflowService integrationWorkflowService;
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        integrationInstanceConfigurationWorkflowService = mock(IntegrationInstanceConfigurationWorkflowService.class);
        integrationInstanceService = mock(IntegrationInstanceService.class);
        integrationInstanceWorkflowService = mock(IntegrationInstanceWorkflowService.class);
        integrationWorkflowService = mock(IntegrationWorkflowService.class);
        workflowService = mock(WorkflowService.class);

        IntegrationInstance integrationInstance = new IntegrationInstance();

        integrationInstance.setIntegrationInstanceConfigurationId(3L);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setInputs(Map.of("channel", "general"));

        when(integrationInstanceService.getIntegrationInstance(5L)).thenReturn(integrationInstance);
        when(integrationWorkflowService.getWorkflowId(5L, "uuid")).thenReturn("workflow");
        when(
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(3L, "workflow"))
                .thenReturn(integrationInstanceConfigurationWorkflow);
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(5L, "workflow"))
            .thenReturn(Optional.<IntegrationInstanceWorkflow>empty());
        when(workflowService.getWorkflow("workflow")).thenReturn(mock(Workflow.class));
    }

    @Test
    void testGetInputMapAddsTheConnectedUserInstanceVariables() {
        WorkflowVariablesResolver workflowVariablesResolver = mock(WorkflowVariablesResolver.class);

        when(workflowVariablesResolver.resolveForJobPrincipal(5L, PlatformType.EMBEDDED))
            .thenReturn(Map.of("CHANNEL", "alerts"));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("workflowVariablesResolver", workflowVariablesResolver);

        assertThat(Map.<String, Object>copyOf(createAccessor(beanFactory).getInputMap(5L, "uuid")))
            .containsEntry("channel", "general")
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("CHANNEL", "alerts"));
    }

    @Test
    void testGetInputMapWithoutAResolverReturnsTheMergedInputs() {
        assertThat(Map.<String, Object>copyOf(createAccessor(new StaticListableBeanFactory()).getInputMap(5L, "uuid")))
            .containsExactly(Map.entry("channel", "general"));
    }

    private IntegrationJobPrincipalAccessor createAccessor(StaticListableBeanFactory beanFactory) {
        return new IntegrationJobPrincipalAccessor(
            mock(IntegrationInstanceConfigurationService.class), integrationInstanceConfigurationWorkflowService,
            integrationInstanceService, integrationInstanceWorkflowService, mock(IntegrationService.class),
            integrationWorkflowService, workflowService, beanFactory.getBeanProvider(WorkflowVariablesResolver.class));
    }
}
