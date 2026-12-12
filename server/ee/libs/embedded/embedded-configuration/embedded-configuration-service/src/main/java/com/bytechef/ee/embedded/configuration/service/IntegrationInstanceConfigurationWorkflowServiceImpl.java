/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflowConnection;
import com.bytechef.ee.embedded.configuration.repository.IntegrationInstanceConfigurationWorkflowConnectionRepository;
import com.bytechef.ee.embedded.configuration.repository.IntegrationInstanceConfigurationWorkflowRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@Transactional
public class IntegrationInstanceConfigurationWorkflowServiceImpl
    implements IntegrationInstanceConfigurationWorkflowService {

    private final IntegrationInstanceConfigurationWorkflowConnectionRepository integrationInstanceConfigurationWorkflowConnectionRepository;
    private final IntegrationInstanceConfigurationWorkflowRepository integrationInstanceConfigurationWorkflowRepository;

    @SuppressFBWarnings("EI")
    public IntegrationInstanceConfigurationWorkflowServiceImpl(
        IntegrationInstanceConfigurationWorkflowConnectionRepository integrationInstanceConfigurationWorkflowConnectionRepository,
        IntegrationInstanceConfigurationWorkflowRepository integrationInstanceConfigurationWorkflowRepository) {

        this.integrationInstanceConfigurationWorkflowConnectionRepository =
            integrationInstanceConfigurationWorkflowConnectionRepository;
        this.integrationInstanceConfigurationWorkflowRepository = integrationInstanceConfigurationWorkflowRepository;
    }

    @Override
    public IntegrationInstanceConfigurationWorkflow create(
        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow) {

        return integrationInstanceConfigurationWorkflowRepository.save(integrationInstanceConfigurationWorkflow);
    }

    @Override
    public List<IntegrationInstanceConfigurationWorkflow> create(
        List<IntegrationInstanceConfigurationWorkflow> integrationInstanceConfigurationWorkflows) {

        return integrationInstanceConfigurationWorkflowRepository.saveAll(integrationInstanceConfigurationWorkflows);
    }

    @Override
    public void delete(long id) {
        integrationInstanceConfigurationWorkflowRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IntegrationInstanceConfigurationWorkflowConnection>
        fetchIntegrationInstanceConfigurationWorkflowConnection(
            long integrationInstanceConfigurationId, String workflowId, String workflowNodeName,
            String workflowConnectionKey) {

        return integrationInstanceConfigurationWorkflowConnectionRepository
            .findByIntegrationInstanceConfigurationIdAndWorkflowIdAndWorkflowNodeNameAndKey(
                integrationInstanceConfigurationId, workflowId, workflowNodeName, workflowConnectionKey);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstanceConfigurationWorkflow> getConnectionIntegrationInstanceConfigurationWorkflows(
        long connectionId) {

        return integrationInstanceConfigurationWorkflowRepository.findAllByConnectionId(connectionId);
    }

    @Override
    public IntegrationInstanceConfigurationWorkflow getIntegrationInstanceConfigurationWorkflow(long id) {
        return integrationInstanceConfigurationWorkflowRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Integration instance configuration workflow not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public IntegrationInstanceConfigurationWorkflowConnection getIntegrationInstanceConfigurationWorkflowConnection(
        long integrationInstanceConfigurationId, String workflowId, String operationName, String key) {

        return OptionalUtils.get(
            integrationInstanceConfigurationWorkflowConnectionRepository
                .findByIntegrationInstanceConfigurationIdAndWorkflowIdAndWorkflowNodeNameAndKey(
                    integrationInstanceConfigurationId, workflowId, operationName, key));
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstanceConfigurationWorkflowConnection>
        getIntegrationInstanceConfigurationWorkflowConnections(
            Long integrationInstanceConfigurationId, String workflowId, String operationName) {

        return integrationInstanceConfigurationWorkflowConnectionRepository
            .findAllByIntegrationInstanceConfigurationIdAndWorkflowIdAndWorkflowNodeName(
                integrationInstanceConfigurationId, workflowId, operationName);
    }

    @Override
    @Transactional(readOnly = true)
    public IntegrationInstanceConfigurationWorkflow getIntegrationInstanceConfigurationWorkflow(
        long integrationInstanceConfigurationId, String workflowId) {

        Assert.notNull(workflowId, "'workflowId' must not be null");

        return OptionalUtils.get(
            integrationInstanceConfigurationWorkflowRepository.findByIntegrationInstanceConfigurationIdAndWorkflowId(
                integrationInstanceConfigurationId, workflowId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstanceConfigurationWorkflow> getIntegrationInstanceConfigurationWorkflows(
        long integrationInstanceConfigurationId) {

        return integrationInstanceConfigurationWorkflowRepository.findAllByIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstanceConfigurationWorkflow> getIntegrationInstanceConfigurationWorkflows(
        List<Long> integrationInstanceConfigurationIds) {

        Assert.notNull(integrationInstanceConfigurationIds, "'integrationInstanceIds' must not be null");

        return integrationInstanceConfigurationWorkflowRepository.findAllByIntegrationInstanceConfigurationIdIn(
            integrationInstanceConfigurationIds);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isConnectionUsed(long connectionId) {
        return !integrationInstanceConfigurationWorkflowConnectionRepository
            .findByConnectionId(connectionId)
            .isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isIntegrationInstanceWorkflowEnabled(long integrationInstanceConfigurationId, String workflowId) {
        Assert.notNull(workflowId, "'workflowId' must not be null");

        return integrationInstanceConfigurationWorkflowRepository
            .findByIntegrationInstanceConfigurationIdAndWorkflowId(integrationInstanceConfigurationId, workflowId)
            .map(IntegrationInstanceConfigurationWorkflow::isEnabled)
            .orElse(false);
    }

    @Override
    public IntegrationInstanceConfigurationWorkflow update(
        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow) {

        IntegrationInstanceConfigurationWorkflow curIntegrationInstanceConfigurationWorkflow = OptionalUtils.get(
            integrationInstanceConfigurationWorkflowRepository.findById(
                Validate.notNull(integrationInstanceConfigurationWorkflow.getId(), "id")));

        curIntegrationInstanceConfigurationWorkflow.setConnections(
            integrationInstanceConfigurationWorkflow.getConnections());
        curIntegrationInstanceConfigurationWorkflow.setEnabled(integrationInstanceConfigurationWorkflow.isEnabled());
        curIntegrationInstanceConfigurationWorkflow.setInputs(integrationInstanceConfigurationWorkflow.getInputs());
        curIntegrationInstanceConfigurationWorkflow.setWorkflowId(
            integrationInstanceConfigurationWorkflow.getWorkflowId());
        curIntegrationInstanceConfigurationWorkflow.setVersion(integrationInstanceConfigurationWorkflow.getVersion());

        return integrationInstanceConfigurationWorkflowRepository.save(curIntegrationInstanceConfigurationWorkflow);
    }

    @Override
    public List<IntegrationInstanceConfigurationWorkflow> update(
        List<IntegrationInstanceConfigurationWorkflow> integrationInstanceConfigurationWorkflows) {

        Assert.notNull(integrationInstanceConfigurationWorkflows, "'integrationInstanceWorkflows' must not be null");

        List<IntegrationInstanceConfigurationWorkflow> updatedIntegrationInstanceConfigurationWorkflows =
            new ArrayList<>();

        for (IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow : integrationInstanceConfigurationWorkflows) {
            updatedIntegrationInstanceConfigurationWorkflows.add(update(integrationInstanceConfigurationWorkflow));
        }

        return updatedIntegrationInstanceConfigurationWorkflows;
    }

    @Override
    public void updateEnabled(Long id, boolean enabled) {
        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            integrationInstanceConfigurationWorkflowRepository.findById(id)
                .orElseThrow();

        integrationInstanceConfigurationWorkflow.setEnabled(enabled);

        integrationInstanceConfigurationWorkflowRepository.save(integrationInstanceConfigurationWorkflow);
    }
}
