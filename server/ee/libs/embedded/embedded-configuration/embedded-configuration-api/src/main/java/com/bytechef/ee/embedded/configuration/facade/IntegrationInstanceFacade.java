/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionIntegrationInstanceWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionableIntegrationDTO;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface IntegrationInstanceFacade {

    void deleteIntegrationInstance(long integrationInstanceId);

    /**
     * Disables the triggers of every enabled workflow of the integration instance, without changing whether the
     * instance is enabled. One failure does not keep the other triggers enabled.
     *
     * @return one line for each trigger or workflow that failed
     */
    List<String> disableIntegrationInstanceTriggers(long integrationInstanceId);

    void enableIntegrationInstance(long integrationInstanceId, boolean enable);

    void enableIntegrationInstanceWorkflow(long integrationInstanceId, String workflowId, boolean enable);

    void enableIntegrationInstanceWorkflowTriggers(long integrationInstanceId, boolean enable);

    long enableIntegrationInstanceWorkflowTriggers(
        long integrationInstanceId, String workflowId, boolean enable);

    IntegrationInstanceDTO getIntegrationInstance(long id);

    ConnectionDTO getIntegrationInstanceConnection(long integrationInstanceId);

    List<ProvisionableIntegrationDTO> getProvisionableIntegrations(long connectedUserId);

    long provisionIntegrationInstance(
        long connectedUserId, long integrationInstanceConfigurationId, Map<String, Object> connectionParameters,
        List<ProvisionIntegrationInstanceWorkflowDTO> workflows);

    void updateIntegrationInstanceConfigurationWorkflowTriggers(
        IntegrationInstanceConfigurationWorkflow previousIntegrationInstanceConfigurationWorkflow,
        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow);

    void updateIntegrationInstanceConnection(long integrationInstanceId, long connectionId);

    void updateIntegrationInstanceCredentials(long integrationInstanceId, Map<String, ?> parameters, int version);

    void updateIntegrationInstanceWorkflow(
        long integrationInstanceId, String workflowId, Map<String, Object> inputs);
}
