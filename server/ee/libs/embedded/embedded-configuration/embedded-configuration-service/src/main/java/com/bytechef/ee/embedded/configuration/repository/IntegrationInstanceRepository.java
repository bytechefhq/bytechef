/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.repository;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface IntegrationInstanceRepository
    extends ListPagingAndSortingRepository<IntegrationInstance, Long>, ListCrudRepository<IntegrationInstance, Long> {

    List<IntegrationInstance> findAllByConnectedUserId(long connectedUserId);

    @Query("SELECT * FROM integration_instance WHERE id = :id FOR UPDATE")
    Optional<IntegrationInstance> findByIdForUpdate(@Param("id") long id);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        JOIN integration on integration_instance_configuration.integration_id = integration.id
        WHERE LOWER(integration.component_name) = LOWER(:componentName)
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        """)
    List<IntegrationInstance> findAllByConnectedUserIdIdAndComponentNameAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("componentName") String componentName,
        @Param("environment") int environment);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        WHERE integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        """)
    List<IntegrationInstance> findAllByConnectedUserIdAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("environment") int environment);

    List<IntegrationInstance> findAllByConnectedUserIdIn(List<Long> connectedUserIds);

    List<IntegrationInstance> findAllByConnectedUserIdAndEnabled(long connectedUserId, boolean enabled);

    List<IntegrationInstance> findAllByIntegrationInstanceConfigurationId(long integrationInstanceConfigurationId);

    List<IntegrationInstance> findAllByIntegrationInstanceConfigurationIdIn(
        List<Long> integrationInstanceConfigurationIds);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        JOIN integration_instance_configuration_workflow on integration_instance_configuration.id = integration_instance_configuration_workflow.integration_instance_configuration_id
        WHERE integration_instance_configuration_workflow.workflow_id = :workflowId
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        """)
    Optional<IntegrationInstance> findByWorkflowIdAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("workflowId") String workflowId,
        @Param("environment") int environment);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration ON integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        JOIN integration_workflow ON integration_workflow.integration_id = integration_instance_configuration.integration_id
        AND integration_workflow.integration_version = integration_instance_configuration.integration_version
        WHERE integration_workflow.uuid = :uuid
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        ORDER BY integration_instance.id DESC
        """)
    List<IntegrationInstance> findAllByConnectedUserIdAndWorkflowUuidAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("uuid") UUID uuid,
        @Param("environment") int environment);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        JOIN integration on integration_instance_configuration.integration_id = integration.id
        WHERE LOWER(integration.component_name) = LOWER(:componentName)
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        ORDER BY integration_instance.enabled DESC, integration_instance.created_date DESC
        LIMIT 1
        """)
    Optional<IntegrationInstance> findFirstByConnectedUserIdIdAndComponentNameAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("componentName") String componentName,
        @Param("environment") int environment);

    @Query("""
        SELECT DISTINCT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance_configuration_id = integration_instance_configuration.id
        JOIN integration on integration_instance_configuration.integration_id = integration.id
        WHERE LOWER(integration.component_name) in (:componentNames)
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        ORDER BY integration_instance.enabled DESC, integration_instance.created_date DESC
        LIMIT 1
        """)
    Optional<IntegrationInstance> findFirstByConnectedUserIdIdAndComponentNamesAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("componentNames") List<String> componentNames,
        @Param("environment") int environment);

    @Query("""
        SELECT integration_instance.* FROM integration_instance
        WHERE integration_instance.connected_user_id = :connectedUserId
        AND integration_instance.integration_instance_configuration_id = :integrationInstanceConfigurationId
        ORDER BY integration_instance.enabled DESC, integration_instance.created_date DESC
        LIMIT 1
        """)
    Optional<IntegrationInstance> findFirstByConnectedUserIdAndIntegrationInstanceConfigurationId(
        @Param("connectedUserId") long connectedUserId,
        @Param("integrationInstanceConfigurationId") long integrationInstanceConfigurationId);

    @Query("""
        SELECT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        WHERE integration_instance_configuration.integration_id = :integrationId
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        ORDER BY integration_instance.enabled DESC, integration_instance.created_date DESC
        LIMIT 1
        """)
    Optional<IntegrationInstance> findFirstByConnectedUserIdAndIntegrationIdAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("integrationId") long integrationId,
        @Param("environment") int environment);

    @Query("""
        SELECT integration_instance.* FROM integration_instance
        JOIN integration_instance_configuration on integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        WHERE integration_instance_configuration.integration_id = :integrationId
        AND integration_instance_configuration.environment = :environment
        AND integration_instance.connected_user_id = :connectedUserId
        ORDER BY integration_instance.created_date, integration_instance.id
        """)
    List<IntegrationInstance> findAllByConnectedUserIdAndIntegrationIdAndEnvironment(
        @Param("connectedUserId") long connectedUserId, @Param("integrationId") long integrationId,
        @Param("environment") int environment);

    @Query("""
        SELECT COUNT(*) > 0
        FROM integration_instance
        WHERE connection_id = :connectionId
        """)
    boolean existsByConnectionId(@Param("connectionId") long connectionId);

    @Query("""
        SELECT connection_id
        FROM integration_instance
        WHERE connection_id IN (:connectionIds)
        """)
    List<Long> findConnectionIdsIn(@Param("connectionIds") Collection<Long> connectionIds);

    @Query("""
        SELECT integration_instance.*
        FROM integration_instance
        JOIN connected_user ON integration_instance.connected_user_id = connected_user.id
        JOIN integration_instance_configuration
            ON integration_instance.integration_instance_configuration_id = integration_instance_configuration.id
        WHERE integration_instance.enabled = TRUE
        AND connected_user.enabled = TRUE
        AND connected_user.environment = :environment
        AND integration_instance_configuration.enabled = TRUE
        AND integration_instance_configuration.environment = :environment
        AND EXISTS (
            SELECT 1 FROM integration_version
            WHERE integration_version.integration_id = integration_instance_configuration.integration_id
            AND integration_version.status = 1
        )
        ORDER BY connected_user.id, integration_instance_configuration.id DESC
        LIMIT 1
        """)
    Optional<IntegrationInstance> findFirstRunnableIntegrationInstance(@Param("environment") int environment);
}
