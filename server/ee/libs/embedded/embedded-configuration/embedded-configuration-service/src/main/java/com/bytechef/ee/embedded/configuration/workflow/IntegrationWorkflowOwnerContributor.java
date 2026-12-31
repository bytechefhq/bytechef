/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.platform.configuration.workflow.WorkflowOwnerContributor;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IntegrationWorkflowOwnerContributor implements WorkflowOwnerContributor {

    private static final String OWNER_TYPE = "INTEGRATION";

    private final IntegrationService integrationService;
    private final IntegrationWorkflowRepository integrationWorkflowRepository;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowOwnerContributor(
        IntegrationService integrationService, IntegrationWorkflowRepository integrationWorkflowRepository,
        WorkflowService workflowService) {

        this.integrationService = integrationService;
        this.integrationWorkflowRepository = integrationWorkflowRepository;
        this.workflowService = workflowService;
    }

    @Override
    public List<String> getDraftWorkflowIds() {
        return integrationWorkflowRepository.findAllDraftWorkflowIds();
    }

    @Override
    public List<WorkflowOwner> getWorkflowOwners(Collection<String> workflowIds) {
        if (workflowIds.isEmpty()) {
            return List.of();
        }

        List<IntegrationWorkflow> integrationWorkflows = integrationWorkflowRepository.findAllByWorkflowIdIn(
            List.copyOf(workflowIds));

        if (integrationWorkflows.isEmpty()) {
            return List.of();
        }

        Map<Long, Integration> integrations = getIntegrations(integrationWorkflows);
        Map<String, String> workflowLabels = getWorkflowLabels(integrationWorkflows);

        boolean visible = SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN);
        List<WorkflowOwner> workflowOwners = new ArrayList<>();

        for (IntegrationWorkflow integrationWorkflow : integrationWorkflows) {
            Integration integration = integrations.get(integrationWorkflow.getIntegrationId());

            if (integration == null) {
                continue;
            }

            String workflowId = integrationWorkflow.getWorkflowId();
            int integrationVersion = integrationWorkflow.getIntegrationVersion();

            workflowOwners.add(
                new WorkflowOwner(
                    workflowId, workflowLabels.getOrDefault(workflowId, workflowId), OWNER_TYPE, integration.getName(),
                    integrationVersion, integrationVersion == integration.getLastIntegrationVersion(),
                    visible));
        }

        return workflowOwners;
    }

    private Map<Long, Integration> getIntegrations(List<IntegrationWorkflow> integrationWorkflows) {
        List<Long> integrationIds = integrationWorkflows.stream()
            .map(IntegrationWorkflow::getIntegrationId)
            .distinct()
            .toList();

        Map<Long, Integration> integrations = new HashMap<>();

        for (Integration integration : integrationService.getIntegrations(integrationIds)) {
            integrations.put(integration.getId(), integration);
        }

        return integrations;
    }

    private Map<String, String> getWorkflowLabels(List<IntegrationWorkflow> integrationWorkflows) {
        List<String> workflowIds = integrationWorkflows.stream()
            .map(IntegrationWorkflow::getWorkflowId)
            .toList();

        Map<String, String> workflowLabels = new HashMap<>();

        for (Workflow workflow : workflowService.getWorkflows(workflowIds)) {
            String label = workflow.getLabel();

            if (label != null) {
                workflowLabels.put(workflow.getId(), label);
            }
        }

        return workflowLabels;
    }
}
