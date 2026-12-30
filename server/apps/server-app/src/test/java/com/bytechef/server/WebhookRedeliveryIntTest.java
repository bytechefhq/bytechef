/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.server;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerExecutionCompleteEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerExecutionErrorEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent;
import com.bytechef.platform.workflow.coordinator.message.route.TriggerCoordinatorMessageRoute;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.job.TriggerDeliveryJob;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.After;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.AopTestUtils;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.quartz.scheduler-name=webhookRedeliveryScheduler")
@Import(PostgreSQLContainerConfiguration.class)
class WebhookRedeliveryIntTest {

    private static final String DELIVERY_ID_HEADER = "X-Delivery-Id";
    private static final Map<String, Object> ORDER = Map.of("orderId", "order-1");
    private static final String SIGNATURE_HEADER = "X-Signature";
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final String TRIGGER_NAME = "trigger_1";
    private static final String TRIGGER_TYPE = "redelivery/v1/newOrder";
    private static final String VALID_SIGNATURE = "valid";

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private HandledEvents handledEvents;

    @Autowired
    private IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MessageBroker messageBroker;

    @LocalServerPort
    private int port;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private RedeliveryComponentHandler redeliveryComponentHandler;

    @Autowired
    private TriggerDeliveryJob triggerDeliveryJob;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @Autowired
    private WorkspaceService workspaceService;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @AfterEach
    void afterEach() {
        httpClient.close();

        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void beforeEach() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        redeliveryComponentHandler.reset();
    }

    @Test
    void testRepeatedRequestStartsOneRun() throws Exception {
        WorkflowExecutionId workflowExecutionId = deployProject();

        assertThat(sendRequest(workflowExecutionId, "delivery-1")).isEqualTo(200);

        awaitHandled(workflowExecutionId, 1);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);

        assertThat(sendRequest(workflowExecutionId, "delivery-1")).isEqualTo(200);

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("order-1");
    }

    @Test
    void testRepeatedRequestWhileTheTriggerRunsStartsOneRun() throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        redeliveryComponentHandler.setTriggerFunction(body -> {
            cyclicBarrier.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

            return body;
        });

        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");
        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED, TriggerExecution.Status.COMPLETED);
        assertThat(countTriggerExecutionOutputs(workflowExecutionId)).isEqualTo(1);
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("order-1");
    }

    @Test
    void testRepeatedRequestContinuesAFailedRun() throws Exception {
        assertRepeatedRequestContinuesAFailedRun(deployProject());
    }

    @Test
    void testRepeatedRequestContinuesAFailedRunOfAConnectedUser() throws Exception {
        IntegrationSubscriber integrationSubscriber = createIntegrationSubscriber();

        assertRepeatedRequestContinuesAFailedRun(integrationSubscriber.workflowExecutionId());
    }

    @Test
    void testRepeatedRequestDoesNotContinueAFailedRunOfAWorkflowTheConnectedUserTurnedOff() throws Exception {
        redeliveryComponentHandler.setConfirmFailing(true);

        IntegrationSubscriber integrationSubscriber = createIntegrationSubscriber();

        WorkflowExecutionId workflowExecutionId = integrationSubscriber.workflowExecutionId();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 1);

        redeliveryComponentHandler.setConfirmFailing(false);

        integrationInstanceWorkflowService.updateEnabled(
            integrationSubscriber.integrationInstanceWorkflowId(), false);

        assertThat(sendRequest(workflowExecutionId, "delivery-1")).isEqualTo(200);

        awaitHandled(workflowExecutionId, 2);

        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED, TriggerExecution.Status.COMPLETED);
        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED);
        assertThat(redeliveryComponentHandler.getConfirmCount()).isEqualTo(1);
    }

    @Test
    void testRepeatedRequestThatTheTriggerRefusesLeavesTheRunFailed() throws Exception {
        redeliveryComponentHandler.setConfirmFailing(true);

        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 1);

        redeliveryComponentHandler.setConfirmFailing(false);
        redeliveryComponentHandler.setTriggerFunction(body -> {
            throw new IllegalStateException("The signature is not valid");
        });

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED, TriggerExecution.Status.FAILED);
        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED);
        assertThat(redeliveryComponentHandler.getConfirmCount()).isEqualTo(1);
    }

    @Test
    void testOtherDeliveryIdStartsAnotherRun() throws Exception {
        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");
        sendRequest(workflowExecutionId, "delivery-2");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId))
            .containsExactly(Job.Status.COMPLETED, Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactlyInAnyOrder("delivery-1", "delivery-2");
    }

    @Test
    void testRepeatedMessageWithoutDeclaredDeliveryIdStartsOneRun() throws Exception {
        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, null);

        awaitHandled(workflowExecutionId, 1);
        repeatMessage(workflowExecutionId);
        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).hasSize(1);

        sendRequest(workflowExecutionId, null);

        awaitHandled(workflowExecutionId, 3);

        assertThat(getJobStatuses(workflowExecutionId))
            .containsExactly(Job.Status.COMPLETED, Job.Status.COMPLETED);
    }

    @Test
    void testRejectedSignatureDoesNotBlockTheValidRequest() throws Exception {
        WorkflowExecutionId workflowExecutionId = deployProject();

        assertThat(sendRequest(workflowExecutionId, "delivery-1", "forged")).isEqualTo(401);
        assertThat(sendRequest(workflowExecutionId, "delivery-1", VALID_SIGNATURE)).isEqualTo(200);

        awaitHandled(workflowExecutionId, 1);

        assertThat(handledEvents.getTriggerWebhookEvents(workflowExecutionId)).hasSize(1);
        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED);
        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
    }

    @Test
    void testEmptyListDoesNotBlockTheRepeat() throws Exception {
        redeliveryComponentHandler.setTriggerFunction(body -> List.of());

        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 1);

        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED);
        assertThat(getJobStatuses(workflowExecutionId)).isEmpty();
        assertThat(getDeliveryIds(workflowExecutionId)).isEmpty();

        redeliveryComponentHandler.reset();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
    }

    @Test
    void testFailedTriggerDoesNotBlockTheRepeat() throws Exception {
        redeliveryComponentHandler.setTriggerFunction(body -> {
            throw new IllegalStateException("The service is not available");
        });

        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 1);

        assertThat(getTriggerExecutionStatuses(workflowExecutionId)).containsExactly(TriggerExecution.Status.FAILED);
        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED);
        assertThat(getDeliveryIds(workflowExecutionId)).isEmpty();

        redeliveryComponentHandler.reset();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED, Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("order-1");
    }

    @Test
    void testRunsThatCannotBeCreatedLeaveOneFailedRun() throws Exception {
        redeliveryComponentHandler.setTriggerFunction(
            body -> List.of(Map.of("orderId", "a"), Map.of("orderId", "b"), Map.of("orderId", "c")));

        WorkflowExecutionId workflowExecutionId = deployProject();

        failSecondRunOfEveryTry();

        try {
            sendRequest(workflowExecutionId, "delivery-1");

            awaitHandled(workflowExecutionId, 1);

            assertThat(jdbcTemplate.queryForObject("SELECT last_value FROM redelivery_sequence", Integer.class))
                .as("Three tries, each fails at its second run")
                .isEqualTo(6);
        } finally {
            jdbcTemplate.execute("DROP TRIGGER redelivery_fail ON context");
            jdbcTemplate.execute("DROP FUNCTION redelivery_fail()");
            jdbcTemplate.execute("DROP SEQUENCE redelivery_sequence");
        }

        assertThat(getTriggerExecutionStatuses(workflowExecutionId)).containsExactly(TriggerExecution.Status.FAILED);
        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED);
        assertThat(getDeliveryIds(workflowExecutionId)).isEmpty();
        assertThat(redeliveryComponentHandler.getRecordedValues()).isEmpty();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(
            Job.Status.FAILED, Job.Status.COMPLETED, Job.Status.COMPLETED, Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void testRepeatedMessageOfAChangedRowStartsOneRun() {
        long workspaceId = createWorkspace();
        long environmentId = Environment.DEVELOPMENT.ordinal();

        long dataTableId = workspaceDataTableFacade.createTable(
            "orders", null, List.of(new ColumnSpec("name", ColumnType.STRING)), workspaceId, environmentId);

        WorkflowExecutionId workflowExecutionId = deployProject(
            workspaceId, "dataTable/v1/recordCreated", Map.of("table", "orders"), "name");

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "first"), environmentId);

        awaitHandled(workflowExecutionId, 1);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);

        repeatMessage(workflowExecutionId);
        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getDeliveryIds(workflowExecutionId)).hasSize(1);
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("first");

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "second"), environmentId);

        awaitHandled(workflowExecutionId, 3);

        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("first", "second");
    }

    @Test
    void testDeleteProjectDeploymentLeavesItsDeliveriesToThePurge() throws Exception {
        WorkflowExecutionId workflowExecutionId = deployProject();

        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 1);

        long projectDeploymentId = workflowExecutionId.getJobPrincipalId();

        List<Long> projectDeploymentIds = getProjectDeploymentIds();

        projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId);

        assertOnlyRemoved(projectDeploymentIds, getProjectDeploymentIds(), projectDeploymentId);
        assertThat(getJobStatuses(workflowExecutionId)).isEmpty();
        assertThat(getTriggerExecutionStatuses(workflowExecutionId)).isEmpty();

        assertDeliveriesGoWithThePurge(workflowExecutionId);
    }

    @Test
    void testDeleteIntegrationInstanceConfigurationLeavesItsDeliveriesToThePurge() throws Exception {
        IntegrationSubscriber integrationSubscriber = createIntegrationSubscriber();

        WorkflowExecutionId workflowExecutionId = integrationSubscriber.workflowExecutionId();

        sendRequest(workflowExecutionId, "delivery-1");
        sendRequest(workflowExecutionId, "delivery-1");

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);

        long integrationInstanceConfigurationId = integrationSubscriber.integrationInstanceConfigurationId();

        List<Long> integrationInstanceConfigurationIds = getIntegrationInstanceConfigurationIds();
        List<Long> integrationInstanceIds = getIntegrationInstanceIds();

        integrationInstanceConfigurationFacade.deleteIntegrationInstanceConfiguration(
            integrationInstanceConfigurationId);

        assertOnlyRemoved(
            integrationInstanceConfigurationIds, getIntegrationInstanceConfigurationIds(),
            integrationInstanceConfigurationId);
        assertOnlyRemoved(
            integrationInstanceIds, getIntegrationInstanceIds(), workflowExecutionId.getJobPrincipalId());

        assertDeliveriesGoWithThePurge(workflowExecutionId);
    }

    private static void assertOnlyRemoved(List<Long> idsBefore, List<Long> idsAfter, long removedId) {
        assertThat(idsBefore).contains(removedId);

        List<Long> expectedIds = idsBefore.stream()
            .filter(id -> id != removedId)
            .toList();

        assertThat(idsAfter).containsExactlyInAnyOrderElementsOf(expectedIds);
    }

    private void assertRepeatedRequestContinuesAFailedRun(WorkflowExecutionId workflowExecutionId) throws Exception {
        redeliveryComponentHandler.setConfirmFailing(true);

        assertThat(sendRequest(workflowExecutionId, "delivery-1")).isEqualTo(200);

        awaitHandled(workflowExecutionId, 1);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.FAILED);

        redeliveryComponentHandler.setConfirmFailing(false);

        assertThat(sendRequest(workflowExecutionId, "delivery-1")).isEqualTo(200);

        awaitHandled(workflowExecutionId, 2);

        assertThat(getJobStatuses(workflowExecutionId)).containsExactly(Job.Status.COMPLETED);
        assertThat(getTriggerExecutionStatuses(workflowExecutionId))
            .containsExactly(TriggerExecution.Status.COMPLETED, TriggerExecution.Status.COMPLETED);
        assertThat(redeliveryComponentHandler.getConfirmCount()).isEqualTo(2);
        assertThat(redeliveryComponentHandler.getRecordedValues()).containsExactly("order-1");
    }

    private void assertDeliveriesGoWithThePurge(WorkflowExecutionId workflowExecutionId) {
        TriggerDeliveryJob unlockedTriggerDeliveryJob = AopTestUtils.getUltimateTargetObject(triggerDeliveryJob);

        unlockedTriggerDeliveryJob.purgeExpiredDeliveries();

        assertThat(getDeliveryIds(workflowExecutionId)).containsExactly("delivery-1");

        Instant createdDate = Instant.now()
            .minus(Duration.ofDays(8));

        jdbcTemplate.update(
            "UPDATE trigger_delivery SET created_date = ? WHERE workflow_execution_id = ?",
            Timestamp.from(createdDate), workflowExecutionId.toString());

        unlockedTriggerDeliveryJob.purgeExpiredDeliveries();

        assertThat(getDeliveryIds(workflowExecutionId)).isEmpty();
    }

    private void awaitHandled(WorkflowExecutionId workflowExecutionId, int messageCount) {
        await()
            .dontCatchUncaughtExceptions()
            .atMost(TIMEOUT)
            .untilAsserted(() -> {
                assertThat(handledEvents.getTriggerWebhookEvents(workflowExecutionId))
                    .as("Handled webhook messages")
                    .hasSizeGreaterThanOrEqualTo(messageCount);

                List<TriggerExecution.Status> triggerExecutionStatuses = getTriggerExecutionStatuses(
                    workflowExecutionId);

                assertThat(triggerExecutionStatuses).allMatch(TriggerExecution.Status::isTerminated);
                assertThat(handledEvents.countTriggerExecutionResults(workflowExecutionId))
                    .as("Handled results of triggers")
                    .isGreaterThanOrEqualTo(triggerExecutionStatuses.size());
                assertThat(getJobStatuses(workflowExecutionId))
                    .allMatch(status -> status == Job.Status.COMPLETED || status == Job.Status.FAILED);
            });
    }

    private int countTriggerExecutionOutputs(WorkflowExecutionId workflowExecutionId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(output) FROM trigger_execution WHERE workflow_execution_id = ?", Integer.class,
            workflowExecutionId.toString());

        return Objects.requireNonNull(count);
    }

    private IntegrationSubscriber createIntegrationSubscriber() {
        Workflow workflow = workflowService.create(
            createDefinition(TRIGGER_TYPE, Map.of(), "orderId"), Workflow.Format.JSON, Workflow.SourceType.JDBC);

        String workflowId = Objects.requireNonNull(workflow.getId());

        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack " + UUID.randomUUID());

        integration = integrationService.create(integration);

        long integrationId = Objects.requireNonNull(integration.getId());
        UUID workflowUuid = UUID.randomUUID();

        integrationWorkflowService.addWorkflow(integrationId, 1, workflowId, workflowUuid);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.DEVELOPMENT);
        integrationInstanceConfiguration.setIntegrationId(integrationId);
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Configuration " + UUID.randomUUID());

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long integrationInstanceConfigurationId = Objects.requireNonNull(integrationInstanceConfiguration.getId());

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setInputs(Map.of());
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflow = integrationInstanceConfigurationWorkflowService.create(
            integrationInstanceConfigurationWorkflow);

        integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfigurationId, true);

        ConnectedUser connectedUser = connectedUserService.createConnectedUser(
            "user-" + UUID.randomUUID(), Environment.DEVELOPMENT);

        Connection connection = connectionService.create(
            null, "slack", 1, Environment.DEVELOPMENT.ordinal(), "Slack", Map.of(), PlatformType.EMBEDDED);

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            connectedUser.getId(), Objects.requireNonNull(connection.getId()), integrationInstanceConfigurationId);

        long integrationInstanceId = Objects.requireNonNull(integrationInstance.getId());

        IntegrationInstanceWorkflow integrationInstanceWorkflow =
            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstanceId, Objects.requireNonNull(integrationInstanceConfigurationWorkflow.getId()));

        integrationInstanceWorkflowService.updateEnabled(integrationInstanceWorkflow.getId(), true);

        return new IntegrationSubscriber(
            integrationInstanceConfigurationId, integrationInstanceWorkflow.getId(),
            WorkflowExecutionId.of(
                PlatformType.EMBEDDED, integrationInstanceId, workflowUuid.toString(), TRIGGER_NAME));
    }

    private long createWorkspace() {
        Workspace workspace = workspaceService.create(new Workspace("Redelivery " + UUID.randomUUID()));

        return Objects.requireNonNull(workspace.getId());
    }

    private WorkflowExecutionId deployProject() {
        return deployProject(createWorkspace(), TRIGGER_TYPE, Map.of(), "orderId");
    }

    private WorkflowExecutionId deployProject(
        long workspaceId, String triggerType, Map<String, ?> triggerParameters, String recordedProperty) {

        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("Redelivery " + UUID.randomUUID())
                .workspaceId(workspaceId)
                .build());

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            projectId, createDefinition(triggerType, triggerParameters, recordedProperty));

        int draftProjectVersion = projectFacade.publishProject(projectId, null, false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, draftProjectVersion - 1, Environment.DEVELOPMENT, null, null);

        assertThat(deployedProject.workflows()).singleElement()
            .matches(DeployedWorkflow::enabled);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        return WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(), TRIGGER_NAME);
    }

    private void failSecondRunOfEveryTry() {
        jdbcTemplate.execute("CREATE SEQUENCE redelivery_sequence");
        jdbcTemplate.execute("""
            CREATE FUNCTION redelivery_fail() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
                IF nextval('redelivery_sequence') % 2 = 0 THEN
                    RAISE EXCEPTION 'second run failed';
                END IF;

                RETURN NEW;
            END $$
            """);
        jdbcTemplate.execute("""
            CREATE TRIGGER redelivery_fail BEFORE INSERT ON context
            FOR EACH ROW EXECUTE FUNCTION redelivery_fail()
            """);
    }

    private List<String> getDeliveryIds(WorkflowExecutionId workflowExecutionId) {
        return jdbcTemplate.queryForList(
            "SELECT delivery_id FROM trigger_delivery WHERE workflow_execution_id = ?", String.class,
            workflowExecutionId.toString());
    }

    private List<Long> getIntegrationInstanceConfigurationIds() {
        return jdbcTemplate.queryForList("SELECT id FROM integration_instance_configuration", Long.class);
    }

    private List<Long> getIntegrationInstanceIds() {
        return jdbcTemplate.queryForList("SELECT id FROM integration_instance", Long.class);
    }

    private List<Job.Status> getJobStatuses(WorkflowExecutionId workflowExecutionId) {
        PlatformType platformType = workflowExecutionId.getType();

        return jdbcTemplate.query(
            "SELECT job.status FROM job JOIN principal_job ON principal_job.job_id = job.id " +
                "WHERE principal_job.principal_id = ? AND principal_job.type = ? ORDER BY job.id",
            (resultSet, rowNumber) -> Job.Status.values()[resultSet.getInt("status")],
            workflowExecutionId.getJobPrincipalId(), platformType.ordinal());
    }

    private List<Long> getProjectDeploymentIds() {
        return jdbcTemplate.queryForList("SELECT id FROM project_deployment", Long.class);
    }

    private List<TriggerExecution.Status> getTriggerExecutionStatuses(WorkflowExecutionId workflowExecutionId) {
        return jdbcTemplate.query(
            "SELECT status FROM trigger_execution WHERE workflow_execution_id = ? ORDER BY id",
            (resultSet, rowNumber) -> TriggerExecution.Status.values()[resultSet.getInt("status")],
            workflowExecutionId.toString());
    }

    private void repeatMessage(WorkflowExecutionId workflowExecutionId) {
        List<TriggerWebhookEvent> triggerWebhookEvents = handledEvents.getTriggerWebhookEvents(workflowExecutionId);

        messageBroker.send(TriggerCoordinatorMessageRoute.TRIGGER_WEBHOOK_EVENTS, triggerWebhookEvents.getFirst());
    }

    private int sendRequest(WorkflowExecutionId workflowExecutionId, @Nullable String deliveryId) throws Exception {
        return sendRequest(workflowExecutionId, deliveryId, VALID_SIGNATURE);
    }

    private int sendRequest(WorkflowExecutionId workflowExecutionId, @Nullable String deliveryId, String signature)
        throws Exception {

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + "/webhooks/" + workflowExecutionId))
            .header("Content-Type", "application/json")
            .header(SIGNATURE_HEADER, signature)
            .timeout(TIMEOUT)
            .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.write(ORDER)));

        if (deliveryId != null) {
            httpRequestBuilder.header(DELIVERY_ID_HEADER, deliveryId);
        }

        HttpResponse<Void> httpResponse = httpClient.send(
            httpRequestBuilder.build(), HttpResponse.BodyHandlers.discarding());

        return httpResponse.statusCode();
    }

    private static String createDefinition(
        String triggerType, Map<String, ?> triggerParameters, String recordedProperty) {

        return JsonUtils.write(
            Map.of(
                "label", "Workflow",
                "triggers",
                List.of(Map.of("name", TRIGGER_NAME, "type", triggerType, "parameters", triggerParameters)),
                "tasks",
                List.of(
                    Map.of(
                        "name", "record_1", "type", "redelivery/v1/record", "parameters",
                        Map.of("value", "=" + TRIGGER_NAME + "." + recordedProperty)),
                    Map.of("name", "confirm_1", "type", "redelivery/v1/confirm", "parameters", Map.of()))));
    }

    private record IntegrationSubscriber(
        long integrationInstanceConfigurationId, long integrationInstanceWorkflowId,
        WorkflowExecutionId workflowExecutionId) {
    }

    @FunctionalInterface
    interface TriggerFunction {

        Object apply(Object body) throws Exception;
    }

    @Aspect
    static class HandledEvents {

        private final List<Object> events = new CopyOnWriteArrayList<>();

        @After("execution(public void com.bytechef.platform.workflow.coordinator.TriggerCoordinator.on*(..))")
        public void afterEvent(JoinPoint joinPoint) {
            Object[] arguments = joinPoint.getArgs();

            events.add(arguments[0]);
        }

        long countTriggerExecutionResults(WorkflowExecutionId workflowExecutionId) {
            return events.stream()
                .map(HandledEvents::getFinishedTriggerExecution)
                .filter(Objects::nonNull)
                .filter(triggerExecution -> isSame(workflowExecutionId, triggerExecution.getWorkflowExecutionId()))
                .count();
        }

        List<TriggerWebhookEvent> getTriggerWebhookEvents(WorkflowExecutionId workflowExecutionId) {
            return events.stream()
                .filter(TriggerWebhookEvent.class::isInstance)
                .map(TriggerWebhookEvent.class::cast)
                .filter(event -> isSame(workflowExecutionId, event.getWorkflowExecutionId()))
                .toList();
        }

        private static @Nullable TriggerExecution getFinishedTriggerExecution(Object event) {
            return switch (event) {
                case TriggerExecutionCompleteEvent completeEvent -> completeEvent.getTriggerExecution();
                case TriggerExecutionErrorEvent errorEvent -> errorEvent.getTriggerExecution();
                default -> null;
            };
        }

        private static boolean isSame(
            WorkflowExecutionId workflowExecutionId, WorkflowExecutionId otherWorkflowExecutionId) {

            return Objects.equals(workflowExecutionId.toString(), otherWorkflowExecutionId.toString());
        }
    }

    static class RedeliveryComponentHandler implements ComponentHandler {

        private final ComponentDefinition componentDefinition;
        private final AtomicInteger confirmCount = new AtomicInteger();
        private volatile boolean confirmFailing;
        private final List<String> recordedValues = new CopyOnWriteArrayList<>();
        private volatile TriggerFunction triggerFunction = body -> body;

        RedeliveryComponentHandler() {
            this.componentDefinition = component("redelivery")
                .title("Redelivery")
                .triggers(
                    trigger("newOrder")
                        .title("New Order")
                        .type(TriggerType.STATIC_WEBHOOK)
                        .output()
                        .webhookDeliveryId(WebhookDeliveryId.header(DELIVERY_ID_HEADER))
                        .webhookValidate(
                            (inputParameters, headers, parameters, body, method, context) -> headers
                                .firstValue(SIGNATURE_HEADER)
                                .filter(VALID_SIGNATURE::equals)
                                .map(signature -> WebhookValidateResponse.ok())
                                .orElseGet(WebhookValidateResponse::unauthorized))
                        .webhookRequest(
                            (
                                inputParameters, connectionParameters, headers, parameters, body, method,
                                webhookEnableOutputParameters, context) -> triggerFunction.apply(body.getContent())))
                .actions(
                    action("confirm")
                        .title("Confirm")
                        .perform(
                            (ActionDefinition.PerformFunction) (inputParameters, connectionParameters, context) -> {
                                confirmCount.incrementAndGet();

                                if (confirmFailing) {
                                    throw new IllegalStateException("The service is not available");
                                }

                                return null;
                            }),
                    action("record")
                        .title("Record")
                        .properties(string("value"))
                        .perform(
                            (ActionDefinition.PerformFunction) (inputParameters, connectionParameters, context) -> {
                                recordedValues.add(inputParameters.getRequiredString("value"));

                                return null;
                            }));
        }

        @Override
        public ComponentDefinition getDefinition() {
            return componentDefinition;
        }

        int getConfirmCount() {
            return confirmCount.get();
        }

        List<String> getRecordedValues() {
            return List.copyOf(recordedValues);
        }

        void reset() {
            confirmCount.set(0);
            recordedValues.clear();

            confirmFailing = false;

            triggerFunction = body -> body;
        }

        void setConfirmFailing(boolean confirmFailing) {
            this.confirmFailing = confirmFailing;
        }

        void setTriggerFunction(TriggerFunction triggerFunction) {
            this.triggerFunction = triggerFunction;
        }
    }

    @TestConfiguration
    static class WebhookRedeliveryIntTestConfiguration {

        @Bean
        HandledEvents handledEvents() {
            return new HandledEvents();
        }

        @Bean
        @Primary
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }

        @Bean("redelivery_v1_ComponentHandler")
        RedeliveryComponentHandler redeliveryComponentHandler() {
            return new RedeliveryComponentHandler();
        }
    }
}
