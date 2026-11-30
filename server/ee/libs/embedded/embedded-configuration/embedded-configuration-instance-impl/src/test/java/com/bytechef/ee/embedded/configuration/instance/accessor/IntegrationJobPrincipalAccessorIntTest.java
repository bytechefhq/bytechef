/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.instance.accessor;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.instance.config.IntegrationJobPrincipalAccessorIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalSummary;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = IntegrationJobPrincipalAccessorIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class IntegrationJobPrincipalAccessorIntTest {

    private static final long CONNECTED_USER_ID = 1L;
    private static final long CONNECTION_ID = 1L;

    private static final String WORKFLOW_DEFINITION = """
        {"label":"Sync contacts","inputs":[\
        {"name":"accountId","type":"string","internalOnly":true},{"name":"region","type":"string"}],\
        "tasks":[]}
        """;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Autowired
    private IntegrationJobPrincipalAccessor integrationJobPrincipalAccessor;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private WorkflowService workflowService;

    private long integrationId;
    private String integrationName;
    private String workflowId;
    private String workflowUuid;

    @BeforeEach
    void beforeEach() {
        Integration integration = new Integration();

        integration.setComponentName("hubspot");
        integration.setName("HubSpot " + UUID.randomUUID());

        integration = integrationService.create(integration);

        integrationId = integration.getId();
        integrationName = integration.getName();
        Workflow workflow = workflowService.create(WORKFLOW_DEFINITION, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        workflowId = workflow.getId();

        IntegrationWorkflow integrationWorkflow = integrationWorkflowService.addWorkflow(integrationId, 1, workflowId);

        workflowUuid = integrationWorkflow.getUuidAsString();
    }

    @Test
    void testIsConnectionUsedWhenAnIntegrationInstanceUsesTheConnection() {
        long connectionId = createUniqueConnectionId();

        integrationInstanceService.create(
            CONNECTED_USER_ID, connectionId, createIntegrationInstanceConfiguration(true, true, Map.of()));

        assertThat(integrationJobPrincipalAccessor.isConnectionUsed(connectionId)).isTrue();
    }

    @Test
    void testIsConnectionUsedIsFalseForAConnectionNothingUses() {
        createIntegrationInstanceConfiguration(true, true, Map.of());

        assertThat(integrationJobPrincipalAccessor.isConnectionUsed(createUniqueConnectionId())).isFalse();
    }

    @Test
    void testIsWorkflowEnabledUsesConfigurationIdNotInstanceId() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(true, true, Map.of());

        long integrationInstanceId = createIntegrationInstanceWithDecoyConfiguration(
            integrationInstanceConfigurationId, Map.of());

        assertThat(integrationJobPrincipalAccessor.isWorkflowEnabled(integrationInstanceId, workflowUuid)).isTrue();
    }

    @Test
    void testIsWorkflowEnabledReturnsFalseWhenConfigurationDisabled() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(false, true, Map.of());

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        assertThat(integrationJobPrincipalAccessor.isWorkflowEnabled(integrationInstanceId, workflowUuid)).isFalse();
    }

    @Test
    void testGetInputMapUsesConfigurationIdNotInstanceId() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            true, true, Map.of("region", "eu"));

        long integrationInstanceId = createIntegrationInstanceWithDecoyConfiguration(
            integrationInstanceConfigurationId, Map.of("region", "decoy"));

        Map<String, ?> inputMap = integrationJobPrincipalAccessor.getInputMap(integrationInstanceId, workflowUuid);

        assertThat(inputMap).isEqualTo(Map.of("region", "eu"));
    }

    @Test
    void testGetInputMapMergesConnectedUserInputsOverConfigurationInputs() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            true, true, Map.of("apiKey", "config-key", "region", "eu"));

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                integrationInstanceConfigurationId, workflowId);

        IntegrationInstanceWorkflow integrationInstanceWorkflow =
            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstanceId, integrationInstanceConfigurationWorkflow.getId());

        integrationInstanceWorkflow.setInputs(
            Map.of("apiKey", "user-key", "contactMapping", Map.of("objectType", "contacts", "mappings", List.of())));

        integrationInstanceWorkflowService.update(integrationInstanceWorkflow);

        Map<String, Object> inputMap = Map.copyOf(
            integrationJobPrincipalAccessor.getInputMap(integrationInstanceId, workflowUuid));

        assertThat(inputMap)
            .containsEntry("apiKey", "user-key")
            .containsEntry("region", "eu")
            .containsEntry("contactMapping", Map.of("objectType", "contacts", "mappings", List.of()));
    }

    @Test
    void testGetInputMapKeepsTheConfigurationValueOfAnInternalOnlyInput() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            true, true, Map.of("accountId", "vendor-account", "region", "eu"));

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        createIntegrationInstanceWorkflow(
            integrationInstanceConfigurationId, integrationInstanceId,
            Map.of("accountId", "user-account", "region", "us"));

        Map<String, ?> inputMap = integrationJobPrincipalAccessor.getInputMap(integrationInstanceId, workflowUuid);

        assertThat(inputMap).isEqualTo(Map.of("accountId", "vendor-account", "region", "us"));
    }

    @Test
    void testGetInputMapIgnoresAStoredInstanceValueOfAnInternalOnlyInput() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            true, true, Map.of("region", "eu"));

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        createIntegrationInstanceWorkflow(
            integrationInstanceConfigurationId, integrationInstanceId, Map.of("accountId", "legacy"));

        Map<String, ?> inputMap = integrationJobPrincipalAccessor.getInputMap(integrationInstanceId, workflowUuid);

        assertThat(inputMap).isEqualTo(Map.of("region", "eu"));
    }

    @Test
    void testGetInputMapReturnsConfigurationInputsWhenConnectedUserHasNoRow() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            true, true, Map.of("apiKey", "config-key"));

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        Map<String, ?> inputMap = integrationJobPrincipalAccessor.getInputMap(integrationInstanceId, workflowUuid);

        assertThat(inputMap).isEqualTo(Map.of("apiKey", "config-key"));
    }

    @Test
    void testGetJobPrincipalSummaryDescribesTheIntegration() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(true, true, Map.of());

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        assertThat(integrationJobPrincipalAccessor.getJobPrincipalSummary(integrationInstanceId, workflowId))
            .isEqualTo(new JobPrincipalSummary(Environment.PRODUCTION.ordinal(), integrationId, integrationName, 1));
    }

    @Test
    void testGetJobPrincipalSummaryReportsTheIntegrationVersionTheJobRan() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(true, true, Map.of());

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        jdbcTemplate.update(
            "UPDATE integration_instance_configuration SET integration_version = 2 WHERE id = ?",
            integrationInstanceConfigurationId);

        assertThat(integrationJobPrincipalAccessor.getJobPrincipalSummary(integrationInstanceId, workflowId))
            .isEqualTo(new JobPrincipalSummary(Environment.PRODUCTION.ordinal(), integrationId, integrationName, 1));
    }

    @Test
    void testGetJobPrincipalSummaryFallsBackToTheConfigurationVersionForAnUnknownWorkflow() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(true, true, Map.of());

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        jdbcTemplate.update(
            "UPDATE integration_instance_configuration SET integration_version = 2 WHERE id = ?",
            integrationInstanceConfigurationId);

        assertThat(integrationJobPrincipalAccessor.getJobPrincipalSummary(integrationInstanceId, "missing-workflow"))
            .isEqualTo(new JobPrincipalSummary(Environment.PRODUCTION.ordinal(), integrationId, integrationName, 2));
    }

    @Test
    void testGetJobPrincipalSummaryHasNoNameWhenTheIntegrationIsMissing() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(true, true, Map.of());

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.execute("SET LOCAL session_replication_role = replica");

            jdbcTemplate.update("DELETE FROM integration WHERE id = ?", integrationId);
        });

        assertThat(integrationJobPrincipalAccessor.getJobPrincipalSummary(integrationInstanceId, workflowId))
            .isEqualTo(new JobPrincipalSummary(Environment.PRODUCTION.ordinal(), integrationId, null, 1));
    }

    private long createIntegrationInstance(long integrationInstanceConfigurationId) {
        IntegrationInstance integrationInstance = integrationInstanceService.create(
            CONNECTED_USER_ID, CONNECTION_ID, integrationInstanceConfigurationId);

        return integrationInstance.getId();
    }

    private static long createUniqueConnectionId() {
        UUID uuid = UUID.randomUUID();

        return uuid.getMostSignificantBits() & Long.MAX_VALUE;
    }

    private void createIntegrationInstanceWorkflow(
        long integrationInstanceConfigurationId, long integrationInstanceId, Map<String, ?> inputs) {

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                integrationInstanceConfigurationId, workflowId);

        IntegrationInstanceWorkflow integrationInstanceWorkflow =
            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstanceId, integrationInstanceConfigurationWorkflow.getId());

        integrationInstanceWorkflow.setInputs(inputs);

        integrationInstanceWorkflowService.update(integrationInstanceWorkflow);
    }

    private long createIntegrationInstanceConfiguration(
        boolean enabled, boolean workflowEnabled, Map<String, ?> workflowInputs) {

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.PRODUCTION);
        integrationInstanceConfiguration.setIntegrationId(integrationId);
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("HubSpot");

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long integrationInstanceConfigurationId = integrationInstanceConfiguration.getId();

        integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfigurationId, enabled);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(workflowEnabled);
        integrationInstanceConfigurationWorkflow.setInputs(workflowInputs);
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

        return integrationInstanceConfigurationId;
    }

    private long createIntegrationInstanceWithDecoyConfiguration(
        long integrationInstanceConfigurationId, Map<String, ?> decoyWorkflowInputs) {

        long integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);

        while (integrationInstanceId <= integrationInstanceConfigurationId) {
            integrationInstanceId = createIntegrationInstance(integrationInstanceConfigurationId);
        }

        long decoyIntegrationInstanceConfigurationId = integrationInstanceConfigurationId;

        while (decoyIntegrationInstanceConfigurationId < integrationInstanceId) {
            decoyIntegrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
                false, false, decoyWorkflowInputs);
        }

        assertThat(decoyIntegrationInstanceConfigurationId).isEqualTo(integrationInstanceId);

        return integrationInstanceId;
    }
}
