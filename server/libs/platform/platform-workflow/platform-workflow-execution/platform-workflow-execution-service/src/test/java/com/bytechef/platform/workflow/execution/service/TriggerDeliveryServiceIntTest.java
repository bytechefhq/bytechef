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

package com.bytechef.platform.workflow.execution.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.config.PlatformWorkflowExecutionIntTestConfiguration;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = PlatformWorkflowExecutionIntTestConfiguration.class)
class TriggerDeliveryServiceIntTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private TriggerDeliveryService triggerDeliveryService;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM trigger_delivery");
        jdbcTemplate.update("DELETE FROM trigger_execution_job");
        jdbcTemplate.update("DELETE FROM trigger_execution");
        jdbcTemplate.update("DELETE FROM job");
    }

    @Test
    void testCreateAndFetchTriggerDelivery() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId("workflow-a", "trigger-a");

        TriggerDelivery triggerDelivery = create(workflowExecutionId, "delivery-1", 11);

        assertThat(triggerDelivery.getId()).isNotNull();

        assertThat(triggerDeliveryService.fetchTriggerDelivery(workflowExecutionId, "delivery-1"))
            .hasValueSatisfying(fetchedTriggerDelivery -> {
                assertThat(fetchedTriggerDelivery.getId()).isEqualTo(triggerDelivery.getId());
                assertThat(fetchedTriggerDelivery.getDeliveryId()).isEqualTo("delivery-1");
                assertThat(fetchedTriggerDelivery.getTriggerExecutionId()).isEqualTo(11);
                assertThat(fetchedTriggerDelivery.getWorkflowExecutionId())
                    .hasToString(workflowExecutionId.toString());
                assertThat(fetchedTriggerDelivery.getCreatedDate()).isNotNull();
                assertThat(fetchedTriggerDelivery.getStartRequestedDate()).isNotNull();
            });
        assertThat(triggerDeliveryService.fetchTriggerDelivery(workflowExecutionId, "delivery-2")).isEmpty();
    }

    @Test
    void testCreateRequiresTheTransactionOfTheCaller() {
        assertThatThrownBy(
            () -> triggerDeliveryService.create(
                getWorkflowExecutionId("workflow-a", "trigger-a"), "delivery-1", 11))
                    .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void testCreateRejectsATakenWorkflowExecutionIdAndDeliveryId() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId("workflow-a", "trigger-a");

        create(workflowExecutionId, "delivery-1", 11);

        assertThatThrownBy(() -> create(workflowExecutionId, "delivery-1", 12))
            .isInstanceOf(DuplicateKeyException.class);

        create(getWorkflowExecutionId("workflow-b", "trigger-a"), "delivery-1", 13);
        create(getWorkflowExecutionId("workflow-a", "trigger-b"), "delivery-1", 14);
        create(workflowExecutionId, "delivery-2", 15);

        assertThat(countTriggerDeliveries()).isEqualTo(4);
    }

    @Test
    void testGetTriggerDeliveriesToStart() {
        long newestId = createRequested(
            "newest", NOW.minus(1, ChronoUnit.MINUTES), Job.Status.CREATED, Job.Status.CREATED, Job.Status.CREATED);
        long oldestId = createRequested(
            "oldest", NOW.minus(3, ChronoUnit.MINUTES), Job.Status.COMPLETED, Job.Status.CREATED);
        long middleId = createRequested("middle", NOW.minus(2, ChronoUnit.MINUTES), Job.Status.CREATED);

        createRequested("started", NOW.minus(4, ChronoUnit.MINUTES), Job.Status.STARTED, Job.Status.COMPLETED);
        createRequested("without-run", NOW.minus(4, ChronoUnit.MINUTES));
        createRequested("too-recent", NOW, Job.Status.CREATED);

        assertThat(triggerDeliveryService.getTriggerDeliveriesToStart(NOW, 10))
            .extracting(TriggerDelivery::getId)
            .containsExactly(oldestId, middleId, newestId);
        assertThat(triggerDeliveryService.getTriggerDeliveriesToStart(NOW, 2))
            .extracting(TriggerDelivery::getId)
            .containsExactly(oldestId, middleId);
    }

    @Test
    void testDeleteTriggerDeliveries() {
        long completedId = createRequested("completed", NOW, Job.Status.COMPLETED);
        long withoutRunId = createRequested("without-run", NOW);
        long waitingId = createRequested("waiting", NOW, Job.Status.COMPLETED, Job.Status.CREATED);
        long newId = createRequested("new", NOW, Job.Status.COMPLETED);

        setCreatedDate(completedId, NOW.minus(2, ChronoUnit.DAYS));
        setCreatedDate(withoutRunId, NOW.minus(2, ChronoUnit.DAYS));
        setCreatedDate(waitingId, NOW.minus(2, ChronoUnit.DAYS));
        setCreatedDate(newId, NOW);

        assertThat(triggerDeliveryService.deleteTriggerDeliveries(NOW.minus(1, ChronoUnit.DAYS))).isEqualTo(2);
        assertThat(jdbcTemplate.queryForList("SELECT id FROM trigger_delivery", Long.class))
            .containsExactlyInAnyOrder(waitingId, newId);
    }

    @Test
    void testTriggerDeliveryOfADeletedTriggerExecution() {
        long id = createRequested("deleted", NOW.minus(1, ChronoUnit.MINUTES), Job.Status.CREATED);

        TriggerDelivery triggerDelivery = triggerDeliveryService.getTriggerDeliveriesToStart(NOW, 10)
            .getFirst();

        triggerExecutionService.delete(triggerDelivery.getTriggerExecutionId());

        assertThat(triggerDeliveryService.getTriggerDeliveriesToStart(NOW, 10)).isEmpty();

        setCreatedDate(id, NOW.minus(2, ChronoUnit.DAYS));

        assertThat(triggerDeliveryService.deleteTriggerDeliveries(NOW.minus(1, ChronoUnit.DAYS))).isEqualTo(1);
        assertThat(countTriggerDeliveries()).isZero();
    }

    private int countTriggerDeliveries() {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trigger_delivery", Integer.class));
    }

    private TriggerDelivery create(
        WorkflowExecutionId workflowExecutionId, String deliveryId, long triggerExecutionId) {

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        return Objects.requireNonNull(
            transactionTemplate.execute(
                status -> triggerDeliveryService.create(workflowExecutionId, deliveryId, triggerExecutionId)));
    }

    private long createRequested(String deliveryId, Instant startRequestedDate, Job.Status... jobStatuses) {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId("workflow-a", "trigger-a");

        TriggerExecution triggerExecution = TriggerExecution.builder()
            .status(TriggerExecution.Status.COMPLETED)
            .workflowExecutionId(workflowExecutionId)
            .workflowTrigger(new WorkflowTrigger(Map.of("name", "trigger", "type", "manual/v1/manual")))
            .build();

        for (Job.Status jobStatus : jobStatuses) {
            triggerExecution.addJobId(createJob(jobStatus));
        }

        triggerExecution = triggerExecutionService.create(triggerExecution);

        TriggerDelivery triggerDelivery = create(
            workflowExecutionId, deliveryId, Objects.requireNonNull(triggerExecution.getId()));

        long id = Objects.requireNonNull(triggerDelivery.getId());

        triggerDeliveryService.updateStartRequestedDate(id, startRequestedDate);

        return id;
    }

    private long createJob(Job.Status status) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "INSERT INTO job (workflow_id, status, current_task, start_date, priority, created_date, " +
                    "created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES ('workflow-1', ?, 0, now(), 0, now(), 'system', now(), 'system', 0) RETURNING id",
                Long.class, status.ordinal()));
    }

    private void setCreatedDate(long id, Instant createdDate) {
        jdbcTemplate.update(
            "UPDATE trigger_delivery SET created_date = ? WHERE id = ?", Timestamp.from(createdDate), id);
    }

    private static WorkflowExecutionId getWorkflowExecutionId(String workflowUuid, String triggerName) {
        return WorkflowExecutionId.of(PlatformType.AUTOMATION, 9L, workflowUuid, triggerName);
    }
}
