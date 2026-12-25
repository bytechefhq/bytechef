/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.repository.IntegrationInstanceRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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
public class IntegrationInstanceServiceImpl implements IntegrationInstanceService {

    private final IntegrationInstanceRepository integrationInstanceRepository;

    @SuppressFBWarnings("EI")
    public IntegrationInstanceServiceImpl(IntegrationInstanceRepository integrationInstanceRepository) {
        this.integrationInstanceRepository = integrationInstanceRepository;
    }

    @Override
    public IntegrationInstance create(IntegrationInstance integrationInstance) {
        return integrationInstanceRepository.save(integrationInstance);
    }

    @Override
    public IntegrationInstance create(
        long connectedUserId, long connectionId, long integrationInstanceConfigurationId,
        @Nullable String provisionedBy) {

        IntegrationInstance integrationInstance = new IntegrationInstance();

        integrationInstance.setConnectedUserId(connectedUserId);
        integrationInstance.setConnectionId(connectionId);
        integrationInstance.setIntegrationInstanceConfigurationId(integrationInstanceConfigurationId);
        integrationInstance.setEnabled(true);
        integrationInstance.setProvisionedBy(provisionedBy);

        return integrationInstanceRepository.save(integrationInstance);
    }

    @Override
    public void delete(long id) {
        integrationInstanceRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IntegrationInstance> fetchIntegrationInstance(long id) {
        return integrationInstanceRepository.findById(id);
    }

    @Override
    public Optional<IntegrationInstance> fetchIntegrationInstance(
        long connectedUserId, String componentName, Environment environment) {

        return integrationInstanceRepository.findFirstByConnectedUserIdIdAndComponentNameAndEnvironment(
            connectedUserId, componentName, environment.ordinal());
    }

    @Override
    public Optional<IntegrationInstance> fetchIntegrationInstance(
        long connectedUserId, long integrationInstanceConfigurationId) {

        return integrationInstanceRepository.findFirstByConnectedUserIdAndIntegrationInstanceConfigurationId(
            connectedUserId, integrationInstanceConfigurationId);
    }

    @Override
    public Optional<IntegrationInstance> fetchFirstRunnableIntegrationInstance(Environment environment) {
        return integrationInstanceRepository.findFirstRunnableIntegrationInstance(environment.ordinal());
    }

    @Override
    public Optional<IntegrationInstance> fetchIntegrationInstanceByIntegrationId(
        long connectedUserId, long integrationId, Environment environment) {

        return integrationInstanceRepository.findFirstByConnectedUserIdAndIntegrationIdAndEnvironment(
            connectedUserId, integrationId, environment.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getConnectedUserIntegrationInstancesByIntegrationId(
        long connectedUserId, long integrationId, Environment environment) {

        return integrationInstanceRepository.findAllByConnectedUserIdAndIntegrationIdAndEnvironment(
            connectedUserId, integrationId, environment.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByConnectionId(long connectionId) {
        return integrationInstanceRepository.existsByConnectionId(connectionId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getConnectionIdsIn(Set<Long> connectionIds) {
        if (connectionIds.isEmpty()) {
            return Set.of();
        }

        return new LinkedHashSet<>(integrationInstanceRepository.findConnectionIdsIn(connectionIds));
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getConnectedUserIntegrationInstances(long connectedUserId) {
        return integrationInstanceRepository.findAllByConnectedUserId(connectedUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getConnectedUserIntegrationInstances(long connectedUserId, boolean enabled) {
        return integrationInstanceRepository.findAllByConnectedUserIdAndEnabled(connectedUserId, enabled);
    }

    @Override
    public List<IntegrationInstance> getConnectedUserIntegrationInstances(
        long connectedUserId, Environment environment) {

        return integrationInstanceRepository.findAllByConnectedUserIdAndEnvironment(
            connectedUserId, environment.ordinal());
    }

    @Override
    public List<IntegrationInstance> getIntegrationInstances(
        long connectedUserId, String componentName, Environment environment) {

        return integrationInstanceRepository.findAllByConnectedUserIdIdAndComponentNameAndEnvironment(
            connectedUserId, componentName, environment.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getConnectedUserIntegrationInstances(List<Long> connectedUserIds) {
        return integrationInstanceRepository.findAllByConnectedUserIdIn(connectedUserIds);
    }

    @Override
    public IntegrationInstance getIntegrationInstance(
        long connectedUserId, List<String> componentNames, Environment environment) {

        if (componentNames.isEmpty()) {
            throw new NoSuchElementException("No integration instance matches an empty list of component names");
        }

        List<String> lowercasedComponentNames = componentNames.stream()
            .map(String::toLowerCase)
            .toList();

        return OptionalUtils.get(
            integrationInstanceRepository.findFirstByConnectedUserIdIdAndComponentNamesAndEnvironment(
                connectedUserId, lowercasedComponentNames, environment.ordinal()));
    }

    @Override
    @Transactional(readOnly = true)
    public IntegrationInstance getIntegrationInstance(long id) {
        return integrationInstanceRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Integration instance not found"));
    }

    @Override
    public IntegrationInstance lockIntegrationInstance(long id) {
        return integrationInstanceRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalArgumentException("Integration instance not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getIntegrationInstanceConfigurationIntegrationInstances(
        List<Long> integrationInstanceConfigurationIds) {

        if (integrationInstanceConfigurationIds.isEmpty()) {
            return List.of();
        }

        return integrationInstanceRepository.findAllByIntegrationInstanceConfigurationIdIn(
            integrationInstanceConfigurationIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getIntegrationInstances(List<Long> ids) {
        return integrationInstanceRepository.findAllById(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntegrationInstance> getIntegrationInstancesByWorkflowUuid(
        long connectedUserId, String workflowUuid, Environment environment) {

        UUID uuid;

        try {
            uuid = UUID.fromString(workflowUuid);
        } catch (IllegalArgumentException illegalArgumentException) {
            return List.of();
        }

        return integrationInstanceRepository.findAllByConnectedUserIdAndWorkflowUuidAndEnvironment(
            connectedUserId, uuid, environment.ordinal());
    }

    @Override
    public IntegrationInstance getIntegrationInstance(
        long connectedUserId, String workflowId, Environment environment) {

        return integrationInstanceRepository
            .findByWorkflowIdAndEnvironment(connectedUserId, workflowId, environment.ordinal())
            .orElseThrow(() -> new IllegalArgumentException("Integration instance not found"));
    }

    @Override
    public List<IntegrationInstance> getIntegrationInstances(long integrationInstanceConfigurationId) {
        return integrationInstanceRepository.findAllByIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
    }

    @Override
    public void updateConnectionId(long id, long connectionId) {
        IntegrationInstance integrationInstance = getIntegrationInstance(id);

        integrationInstance.setConnectionId(connectionId);

        integrationInstanceRepository.save(integrationInstance);
    }

    @Override
    public void updateEnabled(long id, boolean enable) {
        IntegrationInstance integrationInstance = getIntegrationInstance(id);

        integrationInstance.setEnabled(enable);

        integrationInstanceRepository.save(integrationInstance);
    }

    @Override
    public IntegrationInstance updateIntegrationInstanceConfigurationId(
        long id, long integrationInstanceConfigurationId) {

        IntegrationInstance integrationInstance = getIntegrationInstance(id);

        integrationInstance.setIntegrationInstanceConfigurationId(integrationInstanceConfigurationId);

        return integrationInstanceRepository.save(integrationInstance);
    }
}
