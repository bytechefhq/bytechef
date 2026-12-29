/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class IntegrationWorkflowSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final IntegrationCodeWorkflowService integrationCodeWorkflowService;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final WorkflowService workflowService;

    IntegrationWorkflowSearchAssetProvider(
        IntegrationCodeWorkflowService integrationCodeWorkflowService, IntegrationService integrationService,
        IntegrationWorkflowService integrationWorkflowService, WorkflowService workflowService) {

        this.integrationCodeWorkflowService = integrationCodeWorkflowService;
        this.integrationService = integrationService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public List<IntegrationWorkflowSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        Map<Long, Integration> integrations = integrationService.getIntegrations()
            .stream()
            .collect(Collectors.toMap(Integration::getId, Function.identity()));

        List<IntegrationWorkflow> integrationWorkflows = integrationWorkflowService.getIntegrationWorkflows()
            .stream()
            .filter(integrationWorkflow -> isInDraft(
                integrationWorkflow, integrations.get(integrationWorkflow.getIntegrationId())))
            .toList();

        if (integrationWorkflows.isEmpty()) {
            return List.of();
        }

        List<String> workflowIds = integrationWorkflows.stream()
            .map(IntegrationWorkflow::getWorkflowId)
            .toList();

        Map<String, Workflow> workflows = workflowService.getWorkflows(workflowIds)
            .stream()
            .collect(Collectors.toMap(Workflow::getId, Function.identity()));

        Set<Long> codeWorkflowIntegrationIds = Set.copyOf(
            integrationCodeWorkflowService.getCodeWorkflowIntegrationIds());

        return integrationWorkflows.stream()
            .filter(integrationWorkflow -> workflows.containsKey(integrationWorkflow.getWorkflowId()))
            .map(integrationWorkflow -> toSearchResult(
                integrationWorkflow, integrations.get(integrationWorkflow.getIntegrationId()),
                workflows.get(integrationWorkflow.getWorkflowId()), codeWorkflowIntegrationIds))
            .filter(result -> matches(result, query) || Strings.CI.contains(result.integrationName(), query))
            .sorted(
                Comparator.comparing((IntegrationWorkflowSearchResult result) -> !matches(result, query))
                    .thenComparing(IntegrationWorkflowSearchResult::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(IntegrationWorkflowSearchResult::integrationName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(IntegrationWorkflowSearchResult::id))
            .limit(limit)
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.INTEGRATION_WORKFLOW;
    }

    private static boolean isInDraft(IntegrationWorkflow integrationWorkflow, @Nullable Integration integration) {
        return integration != null &&
            integrationWorkflow.getIntegrationVersion() == integration.getLastIntegrationVersion();
    }

    private static boolean matches(IntegrationWorkflowSearchResult result, String query) {
        return Strings.CI.contains(result.name(), query) || Strings.CI.contains(result.description(), query);
    }

    private static IntegrationWorkflowSearchResult toSearchResult(
        IntegrationWorkflow integrationWorkflow, Integration integration, Workflow workflow,
        Set<Long> codeWorkflowIntegrationIds) {

        String integrationName = integration.getName();
        String label = workflow.getLabel();

        return new IntegrationWorkflowSearchResult(
            integrationWorkflow.getId(), label == null ? workflow.getId() : label, workflow.getDescription(),
            integration.getId(), integrationName == null ? integration.getComponentName() : integrationName,
            codeWorkflowIntegrationIds.contains(integration.getId()));
    }
}
