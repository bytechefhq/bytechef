/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface IntegrationWorkflowFacade {

    long addWorkflow(long integrationId, String definition);

    void deleteWorkflow(String workflowId);

    List<IntegrationWorkflowDTO> getIntegrationVersionWorkflows(
        long id, int integrationVersion, boolean includeAllFields);

    VersionWorkflowChange getIntegrationVersionWorkflowChange(
        long integrationId, int integrationVersion, String workflowUuid);

    VersionWorkflowChanges getIntegrationVersionWorkflowChanges(long integrationId, int integrationVersion);

    IntegrationWorkflowDTO getIntegrationWorkflow(String workflowId);

    IntegrationWorkflowDTO getIntegrationWorkflow(long integrationWorkflowId);

    List<IntegrationWorkflowDTO> getIntegrationWorkflows();

    List<IntegrationWorkflowDTO> getIntegrationWorkflows(long integrationId);

    void updatePermissionExpression(long integrationWorkflowId, String permissionExpression);

    IntegrationWorkflowDTO updateWorkflow(String workflowId, String definition, int version);
}
