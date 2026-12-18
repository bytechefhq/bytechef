/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.repository.ConnectedUserProjectWorkflowRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ConnectedUserProjectWorkflowServiceImpl implements ConnectedUserProjectWorkflowService {

    private final ConnectedUserProjectWorkflowRepository connectedUserProjectWorkflowRepository;

    public ConnectedUserProjectWorkflowServiceImpl(
        ConnectedUserProjectWorkflowRepository connectedUserProjectWorkflowRepository) {
        this.connectedUserProjectWorkflowRepository = connectedUserProjectWorkflowRepository;
    }

    @Override
    public ConnectedUserProjectWorkflow create(ConnectedUserProjectWorkflow connectedUserProjectWorkflow) {
        return connectedUserProjectWorkflowRepository.save(connectedUserProjectWorkflow);
    }

    @Override
    public void delete(long id) {
        connectedUserProjectWorkflowRepository.deleteById(id);
    }

    @Override
    public void delete(List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows) {
        connectedUserProjectWorkflowRepository.deleteAll(connectedUserProjectWorkflows);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConnectedUserProjectWorkflow> fetchConnectedUserProjectWorkflow(long id) {
        return connectedUserProjectWorkflowRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConnectedUserProjectWorkflow> fetchConnectedUserProjectWorkflow(
        long connectedUserProjectId, String automationUuid) {

        return connectedUserProjectWorkflowRepository.findByConnectedUserProjectIdAndAutomationUuid(
            connectedUserProjectId, automationUuid);
    }

    @Override
    public Optional<ConnectedUserProjectWorkflow> fetchConnectedUserProjectWorkflow(
        long connectedUserProjectId, long projectWorkflowId) {

        return connectedUserProjectWorkflowRepository.findByConnectedUserProjectIdAndProjectWorkflowId(
            connectedUserProjectId, projectWorkflowId);
    }

    @Override
    public Optional<ConnectedUserProjectWorkflow> fetchCopiedConnectedUserProjectWorkflow(
        long connectedUserProjectId, String copiedFromWorkflowUuid) {

        List<ConnectedUserProjectWorkflow> copies = connectedUserProjectWorkflowRepository
            .findAllByConnectedUserProjectIdAndCopiedFromWorkflowUuidOrderByIdDesc(
                connectedUserProjectId, copiedFromWorkflowUuid);

        return copies.stream()
            .findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow> getCopiedConnectedUserProjectWorkflows(String copiedFromWorkflowUuid) {
        return connectedUserProjectWorkflowRepository.findAllByCopiedFromWorkflowUuid(copiedFromWorkflowUuid);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow> getCopiedConnectedUserProjectWorkflows(
        Set<String> copiedFromWorkflowUuids) {

        return connectedUserProjectWorkflowRepository.findAllByCopiedFromWorkflowUuidIn(copiedFromWorkflowUuids);
    }

    @Override
    @Transactional(readOnly = true)
    public ConnectedUserProjectWorkflow getConnectedUserProjectWorkflow(long id) {
        return OptionalUtils.get(connectedUserProjectWorkflowRepository.findById(id));
    }

    @Override
    public ConnectedUserProjectWorkflow getConnectedUserProjectWorkflow(
        long connectedUserProjectId, long projectWorkflowId) {

        return OptionalUtils.get(fetchConnectedUserProjectWorkflow(connectedUserProjectId, projectWorkflowId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow> getConnectedUserProjectWorkflows(
        long connectedUserProjectId) {

        return connectedUserProjectWorkflowRepository.findAllByConnectedUserProjectId(connectedUserProjectId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow> getAutomationConnectedUserProjectWorkflows(Set<String> automationUuids) {
        return connectedUserProjectWorkflowRepository.findAllByAutomationUuidIn(automationUuids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow> getAllConnectedUserProjectWorkflows(long connectedUserId) {
        return connectedUserProjectWorkflowRepository.findAllByConnectedUserId(connectedUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserProjectWorkflow>
        getProjectDeploymentConnectedUserProjectWorkflows(long projectDeploymentId) {
        return connectedUserProjectWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId);
    }

    @Override
    public void incrementWorkflowVersion(long connectedUserProjectId, long projectWorkflowId) {
        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = getConnectedUserProjectWorkflow(
            connectedUserProjectId, projectWorkflowId);

        Integer workflowVersion = connectedUserProjectWorkflow.getWorkflowVersion();

        if (workflowVersion == null) {
            workflowVersion = 0;
        }

        connectedUserProjectWorkflow.setWorkflowVersion(workflowVersion + 1);

        connectedUserProjectWorkflowRepository.save(connectedUserProjectWorkflow);
    }

    @Override
    public ConnectedUserProjectWorkflow update(ConnectedUserProjectWorkflow connectedUserProjectWorkflow) {
        return connectedUserProjectWorkflowRepository.save(connectedUserProjectWorkflow);
    }

    @Override
    public void update(List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows) {
        connectedUserProjectWorkflowRepository.saveAll(connectedUserProjectWorkflows);
    }
}
