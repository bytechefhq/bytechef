/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.dto.ConnectedUserAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserProjectWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowReferenceValuesDTO;
import com.bytechef.ee.embedded.configuration.dto.CopilotChatContextDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionConnectedUserProjectWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionableAutomationProjectDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserProjectFacade {

    void bindWorkflowNodeConnections(String externalUserId, String workflowUuid, Environment environment);

    String copyWorkflowTemplate(String externalUserId, String workflowUuid, Environment environment);

    String createProjectWorkflow(
        String externalUserId, String definition, Environment environment);

    String createProjectWorkflow(
        String externalUserId, String prompt, @Nullable String systemPrompt, Environment environment,
        boolean generate);

    void deleteProjectWorkflow(String externalUserId, String workflowUuid, Environment environment);

    void deleteProjectWorkflow(long connectedUserProjectWorkflowId);

    void deleteConnectedUserProjects(long connectedUserId);

    @Nullable
    String enableProjectWorkflow(
        String externalUserId, String workflowUuid, boolean enable, Long environmentId);

    void enableProjectWorkflow(long connectedUserProjectWorkflowId, boolean enable);

    List<ConnectedUserAutomationProjectConfigurationDTO> getConnectedUserProjectConfigurations(long connectedUserId);

    ConnectedUserProjectWorkflowDTO getConnectedUserProjectWorkflow(
        String externalUserId, String workflowUuid, Long environmentId);

    List<ConnectedUserProjectWorkflowDTO> getConnectedUserProjectWorkflows(
        String externalUserId, Environment environment);

    List<ConnectedUserProjectDTO> getConnectedUserProjects(Long connectedUserId, Environment environment);

    List<ConnectedUserProjectDTO> getConnectedUserProjects(String externalUserId, Environment environment);

    ConnectedUserWorkflowReferenceValuesDTO getProjectWorkflowReferenceValues(long connectedUserProjectWorkflowId);

    List<ProvisionableAutomationProjectDTO> getProvisionableProjects(long connectedUserId);

    CopilotChatContextDTO prepareCopilotChat(String externalUserId, String workflowUuid, Environment environment);

    void provisionProjectWorkflows(
        long connectedUserId, long configurationId, List<ProvisionConnectedUserProjectWorkflowDTO> workflows);

    void publishProjectWorkflow(
        String externalUserId, String workflowUuid, String description, Long environmentId);

    void updateProjectWorkflow(
        String externalUserId, String workflowUuid, String definition, Environment environment);

    void updateProjectWorkflowInputs(
        String externalUserId, String workflowUuid, Map<String, ?> inputs, Long environmentId);

    String updateProjectWorkflow(
        String externalUserId, String workflowUuid, String prompt, @Nullable String systemPrompt,
        Environment environment, boolean generate);

    void updateWorkflowConfigurationConnection(
        String externalUserId, String workflowUuid, String workflowNodeName, String workflowConnectionKey,
        long connectionId, Environment environment);
}
