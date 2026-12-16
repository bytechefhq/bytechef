/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.usage.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.bytechef.ee.embedded.ai.usage.config.EmbeddedAiUsageIntTestConfiguration;
import com.bytechef.ee.embedded.ai.usage.domain.ConnectedUserAiUsage;
import com.bytechef.ee.embedded.ai.usage.repository.ConnectedUserAiUsageRepository;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.platform.ai.usage.domain.AiUsage;
import com.bytechef.ee.platform.ai.usage.repository.AiUsageRepository;
import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = EmbeddedAiUsageIntTestConfiguration.class, properties = "bytechef.edition=ee")
class ConnectedUserAiUsageAttributionContributorIntTest {

    private static final String ACME_TENANT_ID = "acme";
    private static final String GLOBEX_TENANT_ID = "globex";

    @Autowired
    private AiUsageRepository aiUsageRepository;

    @Autowired
    private AiUsageService aiUsageService;

    @Autowired
    private ConnectedUserAiUsageRepository connectedUserAiUsageRepository;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void afterEach() {
        for (String tenantId : List.of(TenantContext.DEFAULT_TENANT_ID, ACME_TENANT_ID, GLOBEX_TENANT_ID)) {
            TenantContext.runWithTenantId(tenantId, () -> aiUsageRepository.deleteAll());
        }
    }

    @Test
    void testSaveLinksAnIntegrationWorkflowToItsConnectedUser() {
        long connectedUserId = createConnectedUser();

        IntegrationInstance integrationInstance = createIntegrationInstance(connectedUserId);

        aiUsageService.save(
            createEvent(createContext(PlatformType.EMBEDDED, null, integrationInstance.getId())));

        AiUsage aiUsage = getAiUsage();
        ConnectedUserAiUsage connectedUserAiUsage = getConnectedUserAiUsage();

        assertThat(connectedUserAiUsage.getAiUsageId()).isEqualTo(aiUsage.getId());
        assertThat(connectedUserAiUsage.getConnectedUserId()).isEqualTo(connectedUserId);
        assertThat(connectedUserAiUsage.getIntegrationId()).isEqualTo(getIntegrationId(integrationInstance));
        assertThat(connectedUserAiUsage.getIntegrationInstanceId()).isEqualTo(integrationInstance.getId());
    }

    @Test
    void testSaveLinksADirectCallWithoutAnIntegrationToItsConnectedUser() {
        long connectedUserId = createConnectedUser();

        aiUsageService.save(createEvent(createContext(PlatformType.EMBEDDED, connectedUserId, null)));

        ConnectedUserAiUsage connectedUserAiUsage = getConnectedUserAiUsage();

        assertThat(connectedUserAiUsage.getConnectedUserId()).isEqualTo(connectedUserId);
        assertThat(connectedUserAiUsage.getIntegrationId()).isNull();
        assertThat(connectedUserAiUsage.getIntegrationInstanceId()).isNull();
    }

    @Test
    void testSaveLinksAnAutomationProjectOfAConnectedUserToIt() {
        long connectedUserId = createConnectedUser();
        long projectId = createProject();

        jdbcTemplate.update(
            """
                INSERT INTO connected_user_project (connected_user_id, project_id, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (?, ?, now(), 'system', now(), 'system', 1)
                """,
            connectedUserId, projectId);

        aiUsageService.save(
            createEvent(createContext(PlatformType.AUTOMATION, null, createProjectDeployment(projectId))));

        ConnectedUserAiUsage connectedUserAiUsage = getConnectedUserAiUsage();

        assertThat(connectedUserAiUsage.getConnectedUserId()).isEqualTo(connectedUserId);
        assertThat(connectedUserAiUsage.getIntegrationId()).isNull();
    }

    @Test
    void testSaveDoesNotLinkAnAutomationProjectOfAWorkspace() {
        aiUsageService.save(
            createEvent(createContext(PlatformType.AUTOMATION, null, createProjectDeployment(createProject()))));

        assertThat(aiUsageRepository.count()).isEqualTo(1);
        assertThat(connectedUserAiUsageRepository.count()).isZero();
    }

    @Test
    void testDeletingTheUsageDeletesTheLink() {
        aiUsageService.save(createEvent(createContext(PlatformType.EMBEDDED, createConnectedUser(), null)));

        aiUsageRepository.deleteAll();

        assertThat(connectedUserAiUsageRepository.count()).isZero();
    }

    @Test
    void testPublishedUsageIsStoredOnlyInTheSchemaOfItsTenant() {
        TenantContext.runWithTenantId(GLOBEX_TENANT_ID, this::createConnectedUser);

        long connectedUserId = TenantContext.callWithTenantId(GLOBEX_TENANT_ID, this::createConnectedUser);

        IntegrationInstance integrationInstance = TenantContext.callWithTenantId(
            GLOBEX_TENANT_ID, () -> createIntegrationInstance(connectedUserId));

        TenantContext.runWithTenantId(
            GLOBEX_TENANT_ID,
            () -> AiUsageEventPublisher.publish(
                createEvent(createContext(PlatformType.EMBEDDED, null, integrationInstance.getId()))));

        await().untilAsserted(
            () -> assertThat(count(GLOBEX_TENANT_ID, "connected_user_ai_usage")).isEqualTo(1));

        assertThat(count(GLOBEX_TENANT_ID, "ai_usage")).isEqualTo(1);

        for (String tenantId : List.of(ACME_TENANT_ID, TenantContext.DEFAULT_TENANT_ID)) {
            assertThat(count(tenantId, "ai_usage")).isZero();
            assertThat(count(tenantId, "connected_user_ai_usage")).isZero();
        }

        ConnectedUserAiUsage connectedUserAiUsage = TenantContext.callWithTenantId(
            GLOBEX_TENANT_ID, this::getConnectedUserAiUsage);

        assertThat(connectedUserAiUsage.getConnectedUserId()).isEqualTo(connectedUserId);
        assertThat(connectedUserAiUsage.getIntegrationInstanceId()).isEqualTo(integrationInstance.getId());
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long count(String tenantId, String tableName) {
        String databaseSchema = TenantContext.callWithTenantId(tenantId, TenantContext::getCurrentDatabaseSchema);

        Long count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM %s.%s".formatted(databaseSchema, tableName), Long.class);

        return Objects.requireNonNull(count);
    }

    private long createConnectedUser() {
        ConnectedUser connectedUser = connectedUserService.createConnectedUser(
            "user-" + UUID.randomUUID(), Environment.PRODUCTION);

        return Objects.requireNonNull(connectedUser.getId());
    }

    private static AiUsageContext createContext(
        PlatformType platformType, Long connectedUserId, Long jobPrincipalId) {

        return AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .connectedUserId(connectedUserId)
            .jobPrincipalId(jobPrincipalId)
            .platformType(platformType)
            .build();
    }

    private static AiUsageEvent createEvent(AiUsageContext aiUsageContext) {
        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150,
            Instant.parse("2026-12-16T10:00:00Z"));
    }

    private IntegrationInstance createIntegrationInstance(long connectedUserId) {
        Integration integration = new Integration();

        integration.setComponentName("openAi");
        integration.setName("integration-" + UUID.randomUUID());

        integration = integrationService.create(integration);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.PRODUCTION);
        integrationInstanceConfiguration.setIntegrationId(integration.getId());
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("configuration-" + UUID.randomUUID());

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        return integrationInstanceService.create(
            connectedUserId, 7L, Objects.requireNonNull(integrationInstanceConfiguration.getId()));
    }

    private long createProject() {
        Long workspaceId = jdbcTemplate.queryForObject(
            """
                INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES ('test-' || gen_random_uuid(), now(), 'system', now(), 'system', 1)
                RETURNING id
                """,
            Long.class);

        Long projectId = jdbcTemplate.queryForObject(
            """
                INSERT INTO project (name, uuid, workspace_id, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES ('project-' || gen_random_uuid(), gen_random_uuid(), ?, now(), 'system', now(), 'system', 1)
                RETURNING id
                """,
            Long.class, workspaceId);

        return Objects.requireNonNull(projectId);
    }

    private long createProjectDeployment(long projectId) {
        Long projectDeploymentId = jdbcTemplate.queryForObject(
            """
                INSERT INTO project_deployment (project_id, project_version, name, enabled, environment, uuid,
                    created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES (?, 1, 'deployment', true, 2, gen_random_uuid(), now(), 'system', now(), 'system', 1)
                RETURNING id
                """,
            Long.class, projectId);

        return Objects.requireNonNull(projectDeploymentId);
    }

    private AiUsage getAiUsage() {
        List<AiUsage> aiUsages = aiUsageRepository.findAll();

        assertThat(aiUsages).hasSize(1);

        return aiUsages.getFirst();
    }

    private ConnectedUserAiUsage getConnectedUserAiUsage() {
        List<ConnectedUserAiUsage> connectedUserAiUsages = connectedUserAiUsageRepository.findAll();

        assertThat(connectedUserAiUsages).hasSize(1);

        return connectedUserAiUsages.getFirst();
    }

    private Long getIntegrationId(IntegrationInstance integrationInstance) {
        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                integrationInstance.getIntegrationInstanceConfigurationId());

        return integrationInstanceConfiguration.getIntegrationId();
    }
}
