/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface IntegrationWorkflowService {

    IntegrationWorkflow addWorkflow(long integrationId, int integrationVersion, String workflowId);

    IntegrationWorkflow addWorkflow(long integrationId, int integrationVersion, String workflowId, UUID uuid);

    void delete(List<Long> ids);

    void delete(long integrationId, int integrationVersion, String workflowId);

    Optional<String> fetchLastWorkflowId(String workflowUuid, Environment environment);

    Optional<IntegrationWorkflow> fetchWorkflowIntegrationWorkflow(String workflowId);

    List<String> getDraftWorkflowIds();

    IntegrationWorkflow getIntegrationWorkflow(long id);

    List<Long> getIntegrationWorkflowIds(long integrationId, int integrationVersion);

    List<IntegrationWorkflow> getIntegrationWorkflows();

    List<IntegrationWorkflow> getIntegrationWorkflows(long integrationId);

    List<IntegrationWorkflow> getIntegrationWorkflows(List<Long> integrationIds);

    List<IntegrationWorkflow> getIntegrationWorkflows(long integrationId, int integrationVersion);

    String getLastWorkflowId(String workflowUuid);

    String getLastWorkflowId(String workflowUuid, Environment environment);

    String getWorkflowId(long integrationInstanceId, String workflowUuid);

    List<String> getWorkflowIds(long integrationId, int integrationVersion);

    IntegrationWorkflow getWorkflowIntegrationWorkflow(String workflowId);

    List<IntegrationWorkflow> getWorkflowIntegrationWorkflows(List<String> workflowIds);

    void publishWorkflow(
        long integrationId, int oldIntegrationVersion, String oldWorkflowId, IntegrationWorkflow integrationWorkflow);

    IntegrationWorkflow update(IntegrationWorkflow integrationWorkflow);

    IntegrationWorkflow updatePermissionExpression(long id, String permissionExpression);
}
