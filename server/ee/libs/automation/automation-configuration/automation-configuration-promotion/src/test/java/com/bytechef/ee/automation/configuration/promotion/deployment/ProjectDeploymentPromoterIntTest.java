/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.projectDeploymentWorkflow;
import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.workflowDefinition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SyncResult;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.exception.ConnectionErrorType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectDeploymentPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ProjectDeploymentPromoterIntTest {

    private static final String DATA_SYNC_LABEL = "Orders to warehouse";
    private static final String NOTIFY_WORKFLOW_LABEL = "Notify";

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    @Autowired
    private ProjectDeploymentPromoter projectDeploymentPromoter;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    private long projectId;

    @BeforeEach
    void beforeEach() {
        long workspaceId = fixture.setUp();

        projectId = fixture.createProject(workspaceId, "Billing");
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testSyncAddsAWorkflowNeedingARequiredInputDisabledWithoutSourceInputs() {
        fixture.addWorkflowDefinition(
            projectId,
            workflowDefinition(
                "Sync Accounts",
                "[{\"name\": \"accountId\", \"label\": \"Account\", \"type\": \"string\", \"required\": true}]",
                "[]"));
        fixture.publish(projectId, "v1");

        String workflowId = fixture.workflowId(projectId, 1, "Sync Accounts");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(projectDeploymentWorkflow(workflowId, true, Map.of("accountId", "dev-1"), List.of())));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        SyncResult syncResult = sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), workflowId);

        assertThat(synced.isEnabled()).isFalse();
        assertThat(synced.getInputs()).isEmpty();
        assertThat(syncResult.warnings())
            .containsExactly("Workflow Sync Accounts needs input values in the target and was added disabled");
    }

    @Test
    void testValidatePromotableRejectsUnpublishedProject() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);

        assertThatThrownBy(() -> projectDeploymentPromoter.validatePromotable(projectId, 1))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED.getErrorKey());
    }

    @Test
    void testValidatePromotableRejectsDraftVersion() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");

        assertThatCode(() -> projectDeploymentPromoter.validatePromotable(projectId, 1)).doesNotThrowAnyException();
        assertThatThrownBy(() -> projectDeploymentPromoter.validatePromotable(projectId, 2))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());
    }

    @Test
    void testSyncOnNewTargetCopiesSourceBindingsThroughMappingsAndReportsUnresolved() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");

        String workflowId = fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL);

        long developmentSlackConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long developmentGithubConnectionId =
            fixture.createConnection("github", 1, Environment.DEVELOPMENT, "github-account");
        long stagingSlackConnectionId = fixture.createConnection(Environment.STAGING);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    workflowId, true, Map.of("k", "v"),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentSlackConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(
                            developmentGithubConnectionId, "github", "createIssue_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        SyncResult syncResult = sync(
            source, target, Map.of(developmentSlackConnectionId, stagingSlackConnectionId), Map.of(), true);

        ProjectDeploymentWorkflow sourceProjectDeploymentWorkflow =
            fixture.getProjectDeploymentWorkflow(getId(source), workflowId);
        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), workflowId);

        assertThat(synced.isEnabled()).isTrue();
        assertThat(synced.getInputs()).isEmpty();
        assertThat(synced.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(stagingSlackConnectionId);
        assertThat(syncResult.unresolvedConnectionIds()).containsExactly(developmentGithubConnectionId);
        assertThat(syncResult.workflowIdMapping())
            .containsExactly(Map.entry(sourceProjectDeploymentWorkflow.getId(), synced.getId()));
        assertThat(syncResult.warnings()).isEmpty();
        assertThat(projectDeploymentService.getProjectDeployment(getId(target)))
            .extracting(ProjectDeployment::getProjectVersion)
            .isEqualTo(1);
    }

    @Test
    void testSyncOnExistingTargetKeepsTargetBindingsInputsAndEnabled() {
        publishNotifyTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long stagingConnectionId = fixture.createConnection(Environment.STAGING);
        long suggestedStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "other-slack");

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of("k", "source"),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), false, Map.of("k", "target"),
                    List.of(new ProjectDeploymentWorkflowConnection(stagingConnectionId, "slack", "sendMessage_1")))));

        SyncResult syncResult = sync(
            source, target, Map.of(), Map.of(developmentConnectionId, suggestedStagingConnectionId), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isFalse();
        assertThat(synced.getInputs()).extractingByKey("k")
            .isEqualTo("target");
        assertThat(synced.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(stagingConnectionId);
        assertThat(syncResult.unresolvedConnectionIds()).isEmpty();
        assertThat(syncResult.warnings()).isEmpty();
        assertThat(projectDeploymentService.getProjectDeployment(getId(target)))
            .extracting(ProjectDeployment::getProjectVersion)
            .isEqualTo(2);
    }

    @Test
    void testSyncSkipsWorkflowsMissingFromTheNewVersionWithWarning() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.addWorkflow(projectId, "Removed");
        fixture.publish(projectId, "v1");
        fixture.deleteWorkflow(fixture.workflowId(projectId, 2, "Removed"));
        fixture.publish(projectId, "v2");

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long stagingConnectionId = fixture.createConnection(Environment.STAGING);

        ProjectDeployment initialSource = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, "Removed"), true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));

        fixture.changeProjectVersion(getId(initialSource), 2);

        ProjectDeployment source = projectDeploymentService.getProjectDeployment(getId(initialSource));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        SyncResult syncResult = sync(
            source, target, Map.of(developmentConnectionId, stagingConnectionId), Map.of(), false);

        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(getId(target))).isEmpty();
        assertThat(syncResult.warnings())
            .containsExactly("Workflow Removed no longer exists in version 2 and was skipped");
        assertThat(syncResult.unresolvedConnectionIds()).isEmpty();
        assertThat(syncResult.workflowIdMapping()).isEmpty();
    }

    @Test
    void testExistingTargetConnectionsCorrelateByUuidNodeAndKey() {
        publishNotifyTwice();

        long firstDevelopmentConnectionId = fixture.createConnection("slack", 1, Environment.DEVELOPMENT, "slack-a");
        long secondDevelopmentConnectionId = fixture.createConnection("slack", 1, Environment.DEVELOPMENT, "slack-b");
        long firstStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-a");
        long secondStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-b");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstDevelopmentConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(
                            secondDevelopmentConnectionId, "slack", "sendMessage_2")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstStagingConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(secondStagingConnectionId, "slack",
                            "sendMessage_9")))));

        ExistingTargetConnectionMap existingTargetConnectionMap = projectDeploymentPromoter.existingTargetConnectionMap(
            source, target);

        assertThat(existingTargetConnectionMap.getTargetConnectionIds(firstDevelopmentConnectionId))
            .containsExactly(firstStagingConnectionId);
        assertThat(existingTargetConnectionMap.getTargetConnectionIds(secondDevelopmentConnectionId)).isEmpty();
    }

    @Test
    void testCollectDataTableNamesReadsTasksAndTriggersDeduplicated() {
        fixture.addWorkflowDefinition(
            projectId,
            "{\"label\": \"Notify\", \"description\": \"Notify\", \"triggers\": [{\"name\": \"trigger_1\", " +
                "\"type\": \"dataTable/v1/recordCreated\", \"parameters\": {\"table\": \"invoices\"}}], " +
                "\"tasks\": [" +
                dataTableTask("findOrders", "dataTable/v1/findRecords", "orders") + ", " +
                dataTableTask("findCustomers", "dataTable/v1/findRecords", "customers") + ", " +
                dataTableTask("findOrdersAgain", "dataTable/v1/getRecord", "orders") + ", " +
                dataTableTask("computed", "dataTable/v1/findRecords", "${trigger.table}") + ", " +
                dataTableTask("send", "slack/v1/sendMessage", "ignored") + "]}");
        fixture.publish(projectId, "v1");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), false, Map.of(), List.of())));

        assertThat(projectDeploymentPromoter.collectDataTableNames(source))
            .containsExactly("orders", "customers", "invoices");
    }

    @Test
    void testCollectDataTableNamesReadsTheToolsOfAnAgent() {
        ProjectDeployment source = createAgentProjectDeployment(
            "\"tools\": [" +
                dataTableTask("dataTable_1", "dataTable/v1/findRecords", "orders") + ", " +
                dataTableTask("dataTable_2", "dataTable/v1/getRecord", "=fromAi('table', 'STRING')") + ", " +
                "{\"name\": \"aiAgentUtils_1\", \"type\": \"aiAgentUtils/v1/approvalToolGate\", \"parameters\": {}, " +
                "\"clusterElements\": {\"tools\": [" +
                dataTableTask("dataTable_3", "dataTable/v1/createRecords", "invoices") + "]}}]");

        assertThat(projectDeploymentPromoter.collectDataTableNames(source))
            .containsExactlyInAnyOrder("orders", "invoices");
    }

    @Test
    void testCollectKnowledgeBasesReadsStepsAndAgents() {
        ProjectDeployment source = createAgentProjectDeployment(
            "\"rag\": [{\"name\": \"questionAnswerRag_1\", \"type\": \"questionAnswerRag/v1/rag\", " +
                "\"parameters\": {}, \"clusterElements\": {\"vectorStore\": {\"name\": \"knowledgeBase_1\", " +
                "\"type\": \"knowledgeBase/v1/vectorStore\", \"parameters\": {\"knowledgeBaseId\": 7}}}}], " +
                "\"tools\": [" +
                "{\"name\": \"knowledgeBase_2\", \"type\": \"knowledgeBase/v1/search\", \"parameters\": " +
                "{\"knowledgeBaseId\": \"8\"}}, " +
                "{\"name\": \"knowledgeBase_3\", \"type\": \"knowledgeBase/v1/search\", \"parameters\": " +
                "{\"knowledgeBaseId\": \"=fromAi('knowledgeBaseId', 'INTEGER')\"}}, " +
                "{\"name\": \"knowledgeBase_4\", \"type\": \"knowledgeBase/v1/search\", \"parameters\": " +
                "{\"knowledgeBaseId\": 9, \"knowledgeBase\": \"Handbook\"}}]");

        assertThat(projectDeploymentPromoter.collectKnowledgeBaseIds(source)).containsExactlyInAnyOrder(7L, 8L);
        assertThat(projectDeploymentPromoter.collectKnowledgeBaseNames(source)).containsExactly("Handbook");
    }

    @Test
    void testCollectSourceBindingsIncludesWorkflowLabel() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");

        String workflowId = fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL);

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    workflowId, true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));

        List<SourceBinding> sourceBindings = projectDeploymentPromoter.collectSourceBindings(source);

        assertThat(sourceBindings).containsExactly(
            new SourceBinding(
                fixture.workflowUuid(workflowId), NOTIFY_WORKFLOW_LABEL, "sendMessage_1", "slack",
                developmentConnectionId));
    }

    @Test
    void testSyncResolvesExistingTargetBindingsPerNodeRatherThanPerConnection() {
        publishNotifyTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long firstStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-a");
        long secondStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-b");

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_2")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstStagingConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(secondStagingConnectionId, "slack",
                            "sendMessage_2")))));

        SyncResult syncResult = sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.getConnections())
            .extracting(
                ProjectDeploymentWorkflowConnection::getWorkflowNodeName,
                ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactlyInAnyOrder(
                tuple("sendMessage_1", firstStagingConnectionId), tuple("sendMessage_2", secondStagingConnectionId));
        assertThat(syncResult.unresolvedConnectionIds()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "googleSheets, 1, true, false", "googleSheets, 1, false, false", "airtable, 2, true, true"
    })
    void testSyncKeepsATargetBindingOnlyForTheSameComponent(
        String newSourceComponentName, int newSourceConnectionVersion, boolean targetEnabled, boolean kept) {

        fixture.addWorkflowDefinition(projectId, dataSyncDefinition("airtable"));
        fixture.publish(projectId, "v1");
        fixture.updateWorkflowDefinition(
            fixture.workflowId(projectId, 2, DATA_SYNC_LABEL), dataSyncDefinition(newSourceComponentName));
        fixture.publish(projectId, "v2");

        String sourceWorkflowId = fixture.workflowId(projectId, 2, DATA_SYNC_LABEL);
        String targetWorkflowId = fixture.workflowId(projectId, 1, DATA_SYNC_LABEL);

        mockDataSyncConnections(sourceWorkflowId, newSourceComponentName);
        mockDataSyncConnections(targetWorkflowId, "airtable");

        long developmentSourceConnectionId = fixture.createConnection(
            newSourceComponentName, newSourceConnectionVersion, Environment.DEVELOPMENT, "source");
        long developmentDestinationConnectionId = fixture.createConnection(
            "postgresql", 1, Environment.DEVELOPMENT, "destination");
        long stagingOldSourceConnectionId = fixture.createConnection("airtable", 1, Environment.STAGING, "old-source");
        long stagingNewSourceConnectionId = fixture.createConnection(
            newSourceComponentName, newSourceConnectionVersion, Environment.STAGING, "new-source");
        long stagingDestinationConnectionId = fixture.createConnection(
            "postgresql", 1, Environment.STAGING, "warehouse");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    dataSyncConnections(developmentSourceConnectionId, developmentDestinationConnectionId))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    targetWorkflowId, targetEnabled, Map.of(),
                    dataSyncConnections(stagingOldSourceConnectionId, stagingDestinationConnectionId))));

        ExistingTargetConnectionMap existingTargetConnectionMap = projectDeploymentPromoter.existingTargetConnectionMap(
            source, target);

        assertThat(existingTargetConnectionMap.getTargetConnectionIds(developmentDestinationConnectionId))
            .containsExactly(stagingDestinationConnectionId);
        assertThat(existingTargetConnectionMap.getTargetConnectionIds(developmentSourceConnectionId))
            .isEqualTo(kept ? List.of(stagingOldSourceConnectionId) : List.of());

        SyncResult syncResult = sync(
            source, target, Map.of(), Map.of(developmentSourceConnectionId, stagingNewSourceConnectionId), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isEqualTo(targetEnabled);
        assertThat(synced.getConnections())
            .extracting(
                ProjectDeploymentWorkflowConnection::getWorkflowConnectionKey,
                ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactlyInAnyOrder(
                tuple("source_1", kept ? stagingOldSourceConnectionId : stagingNewSourceConnectionId),
                tuple("destination_1", stagingDestinationConnectionId));
        assertThat(syncResult.unresolvedConnectionIds()).isEmpty();
    }

    @Test
    void testSyncResolvesNodesWhoseNamesWouldCollideUnderAJoinedStringKey() {
        publishNotifyTwice();

        long firstDevelopmentConnectionId = fixture.createConnection("slack", 1, Environment.DEVELOPMENT, "slack-a");
        long secondDevelopmentConnectionId = fixture.createConnection("slack", 1, Environment.DEVELOPMENT, "slack-b");
        long firstStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-a");
        long secondStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-b");

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, false, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstDevelopmentConnectionId, "b|c", "a"),
                        new ProjectDeploymentWorkflowConnection(secondDevelopmentConnectionId, "c", "a|b")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), false, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstStagingConnectionId, "b|c", "a"),
                        new ProjectDeploymentWorkflowConnection(secondStagingConnectionId, "c", "a|b")))));

        SyncResult syncResult = sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.getConnections())
            .extracting(
                ProjectDeploymentWorkflowConnection::getWorkflowNodeName,
                ProjectDeploymentWorkflowConnection::getWorkflowConnectionKey,
                ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactlyInAnyOrder(
                tuple("a", "b|c", firstStagingConnectionId), tuple("a|b", "c", secondStagingConnectionId));
        assertThat(syncResult.unresolvedConnectionIds()).isEmpty();
    }

    @Test
    void testSyncOnExistingTargetStartsAWorkflowNewToTheTargetWithEmptyInputsAndTheSourceEnabledFlag() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");
        fixture.addWorkflow(projectId, "Added");
        fixture.publish(projectId, "v2");

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long stagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceExistingWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);
        String sourceAddedWorkflowId = fixture.workflowId(projectId, 2, "Added");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(sourceExistingWorkflowId, false, Map.of("k", "source"), List.of()),
                projectDeploymentWorkflow(
                    sourceAddedWorkflowId, true, Map.of("added", "fromSource"),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of("k", "target"),
                    List.of())));

        SyncResult syncResult = sync(
            source, target, Map.of(), Map.of(developmentConnectionId, stagingConnectionId), false);

        ProjectDeploymentWorkflow addedWorkflow =
            fixture.getProjectDeploymentWorkflow(getId(target), sourceAddedWorkflowId);

        assertThat(addedWorkflow.isEnabled()).isTrue();
        assertThat(addedWorkflow.getInputs()).isEmpty();
        assertThat(addedWorkflow.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(stagingConnectionId);

        ProjectDeploymentWorkflow existingWorkflow =
            fixture.getProjectDeploymentWorkflow(getId(target), sourceExistingWorkflowId);

        assertThat(existingWorkflow.isEnabled()).isTrue();
        assertThat(existingWorkflow.getInputs()).extractingByKey("k")
            .isEqualTo("target");
        assertThat(syncResult.warnings()).isEmpty();
    }

    @Test
    void testSyncWritesThroughTheFacadeSoItsConnectionEnvironmentCheckApplies() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long otherDevelopmentConnectionId =
            fixture.createConnection("slack", 1, Environment.DEVELOPMENT, "other-slack");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        assertThatThrownBy(
            () -> sync(
                source, target, Map.of(developmentConnectionId, otherDevelopmentConnectionId), Map.of(), true))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ConnectionErrorType.INVALID_CONNECTION_ENVIRONMENT.getErrorKey());

        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(getId(target))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "true, true, true", "true, false, true", "true, true, false", "false, true, true", "false, false, true"
    })
    void testSyncDisablesAWorkflowLeftWithoutARequiredConnection(
        boolean required, boolean deploymentEnabled, boolean existingWorkflow) {

        mockSendMessageConnection(required);
        publishSendMessageTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));
        ProjectDeployment createdTarget = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            existingWorkflow
                ? List.of(
                    projectDeploymentWorkflow(
                        fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(), List.of()))
                : List.of());

        projectDeploymentService.updateEnabled(getId(createdTarget), deploymentEnabled);

        ProjectDeployment target = projectDeploymentService.getProjectDeployment(getId(createdTarget));

        SyncResult syncResult = sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isEqualTo(!required);
        assertThat(synced.getConnections()).isEmpty();
        assertThat(syncResult.unresolvedConnectionIds()).containsExactly(developmentConnectionId);

        if (required) {
            assertThat(syncResult.warnings())
                .containsExactly(
                    "Workflow Notify needs a connection for slack in the target and was " +
                        (existingWorkflow ? "disabled" : "added disabled"));
        } else {
            assertThat(syncResult.warnings()).isEmpty();
        }
    }

    @Test
    void testSyncKeepsAnEnabledWorkflowWithItsRequiredConnection() {
        mockSendMessageConnection(true);
        publishSendMessageTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long stagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack",
                        "sendMessage_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        SyncResult syncResult = sync(
            source, target, Map.of(), Map.of(developmentConnectionId, stagingConnectionId), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isTrue();
        assertThat(syncResult.warnings()).isEmpty();
    }

    @Test
    void testSyncGivesANewNodeTheTargetConnectionOfTheSameSourceConnection() {
        publishNotifyTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long stagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "staging-slack");
        long suggestedStagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_2")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(stagingConnectionId, "slack", "sendMessage_1")))));

        sync(
            source, target, Map.of(), Map.of(developmentConnectionId, suggestedStagingConnectionId), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(stagingConnectionId, stagingConnectionId);
    }

    @ParameterizedTest
    @CsvSource({
        "slack, true", "github, false"
    })
    void testSyncKeepsATargetConnectionMissingInTheSourceOnlyForTheSameComponent(
        String stepComponentName, boolean kept) {

        mockNotifyConnections(new ComponentConnection(stepComponentName, 1, "sendMessage_1", "slack", true));
        publishSendMessageTwice();

        long stagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(projectDeploymentWorkflow(sourceWorkflowId, true, Map.of(), List.of())));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(stagingConnectionId, "slack", "sendMessage_1")))));

        List<String> predictedWarnings = predictMissingConnectionWarnings(source, target, Map.of());

        SyncResult syncResult = sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isEqualTo(kept);
        assertThat(synced.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .isEqualTo(kept ? List.of(stagingConnectionId) : List.of());

        if (kept) {
            assertThat(predictedWarnings).isEmpty();
            assertThat(syncResult.warnings()).isEmpty();
        } else {
            assertThat(predictedWarnings)
                .containsExactly("Workflow Notify will be disabled unless it gets a connection for github");
            assertThat(syncResult.warnings())
                .containsExactly("Workflow Notify needs a connection for github in the target and was disabled");
        }
    }

    @Test
    void testSyncDropsATargetConnectionOfAStepThatNoLongerExists() {
        mockNotifyConnections(new ComponentConnection("slack", 1, "sendMessage_1", "slack", false));
        publishSendMessageTwice();

        long stagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(projectDeploymentWorkflow(sourceWorkflowId, true, Map.of(), List.of())));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), true, Map.of(),
                    List.of(new ProjectDeploymentWorkflowConnection(stagingConnectionId, "slack", "removed_1")))));

        sync(source, target, Map.of(), Map.of(), false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isTrue();
        assertThat(synced.getConnections()).isEmpty();
    }

    @Test
    void testSyncDisablesAWorkflowWithOnlyOneOfTwoRequiredConnectionsOnTheSameStep() {
        mockNotifyConnections(
            new ComponentConnection("slack", 1, "sendMessage_1", "slack", true),
            new ComponentConnection("github", 1, "sendMessage_1", "github", true));
        publishSendMessageTwice();

        long developmentSlackConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long developmentGithubConnectionId =
            fixture.createConnection("github", 1, Environment.DEVELOPMENT, "github-account");
        long stagingSlackConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentSlackConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(
                            developmentGithubConnectionId, "github", "sendMessage_1")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", List.of());

        Map<Long, Long> suggestedMappings = Map.of(developmentSlackConnectionId, stagingSlackConnectionId);

        assertThat(predictMissingConnectionWarnings(source, target, suggestedMappings))
            .containsExactly("Workflow Notify will be added disabled unless it gets a connection for github");

        SyncResult syncResult = sync(source, target, Map.of(), suggestedMappings, false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isFalse();
        assertThat(syncResult.warnings())
            .containsExactly("Workflow Notify needs a connection for github in the target and was added disabled");
    }

    @Test
    void testSyncLeavesANewStepUnsetWhenTheTargetUsesSeveralConnectionsForItsSourceConnection() {
        mockNotifyConnections(new ComponentConnection("slack", 1, "sendMessage_3", "slack", true));
        publishSendMessageTwice();

        long developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        long firstStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-a");
        long secondStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "slack-b");
        long suggestedStagingConnectionId = fixture.createConnection(Environment.STAGING);

        String sourceWorkflowId = fixture.workflowId(projectId, 2, NOTIFY_WORKFLOW_LABEL);

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    sourceWorkflowId, true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_2"),
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "sendMessage_3")))));
        ProjectDeployment target = fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, NOTIFY_WORKFLOW_LABEL), false, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(firstStagingConnectionId, "slack", "sendMessage_1"),
                        new ProjectDeploymentWorkflowConnection(
                            secondStagingConnectionId, "slack", "sendMessage_2")))));

        List<ProjectDeploymentWorkflow> targetWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(getId(target));

        ProjectDeploymentWorkflow targetWorkflow = targetWorkflows.getFirst();

        projectDeploymentWorkflowService.updateEnabled(targetWorkflow.getId(), true);

        Map<Long, Long> suggestedMappings = Map.of(developmentConnectionId, suggestedStagingConnectionId);

        assertThat(predictMissingConnectionWarnings(source, target, suggestedMappings))
            .containsExactly("Workflow Notify will be disabled unless it gets a connection for slack");

        SyncResult syncResult = sync(source, target, Map.of(), suggestedMappings, false);

        ProjectDeploymentWorkflow synced = fixture.getProjectDeploymentWorkflow(getId(target), sourceWorkflowId);

        assertThat(synced.isEnabled()).isFalse();
        assertThat(synced.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactlyInAnyOrder(firstStagingConnectionId, secondStagingConnectionId);
        assertThat(syncResult.unresolvedConnectionIds()).containsExactly(developmentConnectionId);
        assertThat(syncResult.warnings())
            .containsExactly("Workflow Notify needs a connection for slack in the target and was disabled");
    }

    private List<String> predictMissingConnectionWarnings(
        ProjectDeployment source, ProjectDeployment target, Map<Long, Long> suggestedMappings) {

        return projectDeploymentPromoter.predictMissingConnectionWarnings(
            source, target, projectDeploymentPromoter.existingTargetConnectionMap(source, target), suggestedMappings);
    }

    private SyncResult sync(
        ProjectDeployment source, ProjectDeployment target, Map<Long, Long> requestedMappings,
        Map<Long, Long> suggestedMappings, boolean targetIsNew) {

        ExistingTargetConnectionMap existingTargetConnectionMap = targetIsNew
            ? new ExistingTargetConnectionMap()
            : projectDeploymentPromoter.existingTargetConnectionMap(source, target);

        return projectDeploymentPromoter.sync(
            source, target, requestedMappings, existingTargetConnectionMap, suggestedMappings, targetIsNew);
    }

    private void mockNotifyConnections(ComponentConnection... componentConnections) {
        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTask.class)))
            .thenReturn(List.of(componentConnections));
    }

    private void mockSendMessageConnection(boolean required) {
        mockNotifyConnections(new ComponentConnection("slack", 1, "sendMessage_1", "slack", required));
    }

    private void publishSendMessageTwice() {
        fixture.addWorkflowDefinition(
            projectId,
            workflowDefinition(
                NOTIFY_WORKFLOW_LABEL, "[]", "[{\"name\": \"sendMessage_1\", \"type\": \"slack/v1/sendMessage\"}]"));
        fixture.publish(projectId, "v1");
        fixture.publish(projectId, "v2");
    }

    private void mockDataSyncConnections(String workflowId, String sourceComponentName) {
        when(componentConnectionFacade.getComponentConnection(workflowId, "dataStream_1", "source_1"))
            .thenReturn(new ComponentConnection(sourceComponentName, 1, "dataStream_1", "source_1", true));
        when(componentConnectionFacade.getComponentConnection(workflowId, "dataStream_1", "destination_1"))
            .thenReturn(new ComponentConnection("postgresql", 1, "dataStream_1", "destination_1", true));
    }

    private void publishNotifyTwice() {
        fixture.addWorkflow(projectId, NOTIFY_WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");
        fixture.publish(projectId, "v2");
    }

    private ProjectDeployment createAgentProjectDeployment(String clusterElements) {
        fixture.addAgentWorkflow(
            projectId,
            workflowDefinition(
                "Support Agent", "[]",
                "[{\"name\": \"aiAgent_1\", \"type\": \"aiAgent/v1/chat\", \"parameters\": {}, " +
                    "\"clusterElements\": {" + clusterElements + "}}]"));
        fixture.publish(projectId, "v1");

        return fixture.createProjectDeployment(
            projectId, 1, Environment.DEVELOPMENT, "source",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, "Support Agent"), false, Map.of(), List.of())));
    }

    private static String dataTableTask(String name, String type, String table) {
        return "{\"name\": \"%s\", \"type\": \"%s\", \"parameters\": {\"table\": \"%s\"}}".formatted(
            name, type, table);
    }

    private static List<ProjectDeploymentWorkflowConnection> dataSyncConnections(
        long sourceConnectionId, long destinationConnectionId) {

        return List.of(
            new ProjectDeploymentWorkflowConnection(sourceConnectionId, "source_1", "dataStream_1"),
            new ProjectDeploymentWorkflowConnection(destinationConnectionId, "destination_1", "dataStream_1"));
    }

    private static String dataSyncDefinition(String sourceComponentName) {
        return workflowDefinition(
            DATA_SYNC_LABEL, "[]",
            ("[{\"name\": \"dataStream_1\", \"type\": \"dataStream/v1/stream\", \"clusterElements\": {\"source\": " +
                "{\"name\": \"source_1\", \"type\": \"%s/v1/source\"}, \"destination\": {\"name\": " +
                "\"destination_1\", \"type\": \"postgresql/v1/destination\"}}}]").formatted(sourceComponentName));
    }

    private static long getId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }
}
