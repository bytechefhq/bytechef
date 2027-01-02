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

package com.bytechef.platform.workflow.execution.job;

import static com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.getWorkflowExecutionId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestConfiguration;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.RecordedStart;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryJobFacade;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = TriggerDeliveryIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class TriggerDeliveryJobIntTest {

    private static final Duration DELIVERY_ID_RETENTION = Duration.ofDays(7);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobService jobService;

    @Autowired
    private TriggerDeliveryIntTestFixture triggerDeliveryIntTestFixture;

    @Autowired
    private TriggerDeliveryJobFacade triggerDeliveryJobFacade;

    @Autowired
    private TriggerDeliveryService triggerDeliveryService;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    private TriggerDeliveryJob triggerDeliveryJob;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        webhook.setDeliveryIdRetention(DELIVERY_ID_RETENTION);

        triggerDeliveryJob = new TriggerDeliveryJob(
            applicationProperties, jobFacade, jobService, mock(TenantService.class), triggerDeliveryService,
            triggerExecutionService);
    }

    @AfterEach
    void afterEach() {
        triggerDeliveryIntTestFixture.clear();
    }

    @Test
    void testStartCreatedJobsSendsALostStartEventOnce() {
        List<Long> jobIds = createRunsWithoutStartEvents("delivery-1", 1);

        setStartRequestedAge(Duration.ofMinutes(2));

        triggerDeliveryJob.startCreatedJobs();

        assertThat(getStartedJobIds()).isEqualTo(jobIds);

        triggerDeliveryJob.startCreatedJobs();

        assertThat(getStartedJobIds()).isEqualTo(jobIds);
    }

    @Test
    void testStartCreatedJobsStartsOnlyTheRunStillCreated() {
        List<Long> jobIds = createRunsWithoutStartEvents("delivery-1", 3);

        setJobStatus(jobIds.get(0), Job.Status.STARTED);
        setJobStatus(jobIds.get(2), Job.Status.COMPLETED);
        setStartRequestedAge(Duration.ofMinutes(2));

        triggerDeliveryJob.startCreatedJobs();

        assertThat(getStartedJobIds()).containsExactly(jobIds.get(1));
    }

    @Test
    void testStartCreatedJobsLeavesARunYoungerThanOneMinute() {
        createRunsWithoutStartEvents("delivery-1", 1);

        setStartRequestedAge(Duration.ofSeconds(30));

        triggerDeliveryJob.startCreatedJobs();

        assertThat(getStartedJobIds()).isEmpty();
    }

    @Test
    void testPurgeExpiredDeliveriesDeletesOnlyDeliveriesOlderThanRetention() {
        List<Long> jobIds = createRunsWithoutStartEvents("delivery-old", 1);

        jdbcTemplate.update(
            "UPDATE trigger_delivery SET created_date = ?",
            Timestamp.from(Instant.now()
                .minus(DELIVERY_ID_RETENTION)
                .minus(Duration.ofHours(1))));

        List<Long> newJobIds = createRunsWithoutStartEvents("delivery-new", 1);

        setJobStatus(jobIds.getFirst(), Job.Status.COMPLETED);
        setJobStatus(newJobIds.getFirst(), Job.Status.COMPLETED);

        triggerDeliveryJob.purgeExpiredDeliveries();

        assertThat(jdbcTemplate.queryForList("SELECT delivery_id FROM trigger_delivery", String.class))
            .containsExactly("delivery-new");
    }

    @Test
    void testPurgeComparesTheCreatedDateSetByAuditing() {
        List<Long> jobIds = createRunsWithoutStartEvents("delivery-1", 1);

        setJobStatus(jobIds.getFirst(), Job.Status.COMPLETED);

        Instant now = Instant.now();

        assertThat(triggerDeliveryService.deleteTriggerDeliveries(now.minus(Duration.ofMinutes(1)))).isZero();
        assertThat(triggerDeliveryService.deleteTriggerDeliveries(now.plus(Duration.ofMinutes(1)))).isEqualTo(1);
    }

    private List<Long> createRunsWithoutStartEvents(String deliveryId, int runCount) {
        TriggerExecution triggerExecution = triggerDeliveryIntTestFixture.createTriggerExecution(
            getWorkflowExecutionId("workflow-" + deliveryId, "trigger"), null);

        return triggerDeliveryJobFacade.createJobs(
            triggerExecution, deliveryId,
            Collections.nCopies(runCount, new JobParametersDTO("workflow-1", Map.of(), Map.of())));
    }

    private List<Long> getStartedJobIds() {
        return triggerDeliveryIntTestFixture.getRecordedStarts()
            .stream()
            .map(RecordedStart::jobId)
            .toList();
    }

    private void setJobStatus(long jobId, Job.Status status) {
        jdbcTemplate.update("UPDATE job SET status = ? WHERE id = ?", status.ordinal(), jobId);
    }

    private void setStartRequestedAge(Duration age) {
        jdbcTemplate.update(
            "UPDATE trigger_delivery SET start_requested_date = ?",
            Timestamp.from(Instant.now()
                .minus(age)));
    }
}
