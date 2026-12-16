/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserProjectWorkflowService {

    ConnectedUserProjectWorkflow create(ConnectedUserProjectWorkflow connectedUserProjectWorkflow);

    void delete(long id);

    void delete(List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows);

    Optional<ConnectedUserProjectWorkflow> fetchConnectedUserProjectWorkflow(long id);

    Optional<ConnectedUserProjectWorkflow>
        fetchConnectedUserProjectWorkflow(long connectedUserProjectId, String automationUuid);

    Optional<ConnectedUserProjectWorkflow> fetchConnectedUserProjectWorkflow(
        long connectedUserProjectId, long projectWorkflowId);

    Optional<ConnectedUserProjectWorkflow> fetchCopiedConnectedUserProjectWorkflow(
        long connectedUserProjectId, String copiedFromWorkflowUuid);

    List<ConnectedUserProjectWorkflow> getCopiedConnectedUserProjectWorkflows(String copiedFromWorkflowUuid);

    List<ConnectedUserProjectWorkflow> getCopiedConnectedUserProjectWorkflows(Set<String> copiedFromWorkflowUuids);

    ConnectedUserProjectWorkflow getConnectedUserProjectWorkflow(long id);

    ConnectedUserProjectWorkflow getConnectedUserProjectWorkflow(long connectedUserProjectId, long projectWorkflowId);

    List<ConnectedUserProjectWorkflow> getConnectedUserProjectWorkflows(long connectedUserProjectId);

    List<ConnectedUserProjectWorkflow> getAutomationConnectedUserProjectWorkflows(Set<String> automationUuids);

    List<ConnectedUserProjectWorkflow> getAllConnectedUserProjectWorkflows(long connectedUserId);

    List<ConnectedUserProjectWorkflow> getProjectDeploymentConnectedUserProjectWorkflows(long projectDeploymentId);

    void incrementWorkflowVersion(long connectedUserProjectId, long projectWorkflowId);

    ConnectedUserProjectWorkflow update(ConnectedUserProjectWorkflow connectedUserProjectWorkflow);

    void update(List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows);
}
