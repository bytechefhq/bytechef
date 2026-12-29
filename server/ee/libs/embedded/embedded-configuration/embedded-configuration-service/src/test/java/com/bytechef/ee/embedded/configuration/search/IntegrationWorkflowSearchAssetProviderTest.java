/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationWorkflowSearchAssetProviderTest {

    private final IntegrationCodeWorkflowService integrationCodeWorkflowService =
        mock(IntegrationCodeWorkflowService.class);
    private final IntegrationService integrationService = mock(IntegrationService.class);
    private final IntegrationWorkflowService integrationWorkflowService = mock(IntegrationWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final IntegrationWorkflowSearchAssetProvider searchAssetProvider =
        new IntegrationWorkflowSearchAssetProvider(
            integrationCodeWorkflowService, integrationService, integrationWorkflowService, workflowService);

    @BeforeEach
    void beforeEach() {
        List<Integration> integrations = List.of(createIntegration(5L, "Slack"), createIntegration(6L, null));
        List<IntegrationWorkflow> integrationWorkflows = List.of(
            createIntegrationWorkflow(1L, 5L, 2, "w1"), createIntegrationWorkflow(2L, 6L, 2, "w2"),
            createIntegrationWorkflow(3L, 5L, 1, "w3"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "Sync channels", null), createWorkflow("w2", "Notify slack", "Every hour"));

        when(integrationCodeWorkflowService.getCodeWorkflowIntegrationIds()).thenReturn(List.of(6L));
        when(integrationService.getIntegrations()).thenReturn(integrations);
        when(integrationWorkflowService.getIntegrationWorkflows()).thenReturn(integrationWorkflows);
        when(workflowService.getWorkflows(List.of("w1", "w2"))).thenReturn(workflows);
    }

    @Test
    void testReturnsMatchesOfTheWorkflowBeforeMatchesOfTheIntegration() {
        List<IntegrationWorkflowSearchResult> results = searchAssetProvider.search("SLACK", 10, 0L);

        assertThat(results).containsExactly(
            new IntegrationWorkflowSearchResult(2L, "Notify slack", "Every hour", 6L, "component6", true),
            new IntegrationWorkflowSearchResult(1L, "Sync channels", null, 5L, "Slack", false));
        assertThat(searchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.INTEGRATION_WORKFLOW);
    }

    @Test
    void testReturnsOnlyWorkflowsOfTheLastIntegrationVersion() {
        List<IntegrationWorkflowSearchResult> results = searchAssetProvider.search("", 10, 0L);

        assertThat(results).extracting(IntegrationWorkflowSearchResult::id)
            .containsExactly(2L, 1L);
    }

    private static Integration createIntegration(long id, String name) {
        Integration integration = mock(Integration.class);

        when(integration.getComponentName()).thenReturn("component" + id);
        when(integration.getId()).thenReturn(id);
        when(integration.getLastIntegrationVersion()).thenReturn(2);
        when(integration.getName()).thenReturn(name);

        return integration;
    }

    private static IntegrationWorkflow createIntegrationWorkflow(
        long id, long integrationId, int integrationVersion, String workflowId) {

        IntegrationWorkflow integrationWorkflow = mock(IntegrationWorkflow.class);

        when(integrationWorkflow.getId()).thenReturn(id);
        when(integrationWorkflow.getIntegrationId()).thenReturn(integrationId);
        when(integrationWorkflow.getIntegrationVersion()).thenReturn(integrationVersion);
        when(integrationWorkflow.getWorkflowId()).thenReturn(workflowId);

        return integrationWorkflow;
    }

    private static Workflow createWorkflow(String id, String label, String description) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getDescription()).thenReturn(description);
        when(workflow.getId()).thenReturn(id);
        when(workflow.getLabel()).thenReturn(label);

        return workflow;
    }
}
