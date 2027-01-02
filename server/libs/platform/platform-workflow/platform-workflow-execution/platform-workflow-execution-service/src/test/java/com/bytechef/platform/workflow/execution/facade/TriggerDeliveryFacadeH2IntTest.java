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

package com.bytechef.platform.workflow.execution.facade;

import static com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.getId;
import static com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.getWorkflowExecutionId;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestConfiguration;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.RecordedStart;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = TriggerDeliveryIntTestConfiguration.class)
@Import(H2DataSourceConfiguration.class)
class TriggerDeliveryFacadeH2IntTest {

    private static final String DELIVERY_ID = "delivery-1";
    private static final Map<String, Object> OUTPUT = Map.of("orderId", 17);
    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = getWorkflowExecutionId("workflow-a", "trigger_1");

    @Autowired
    private TriggerDeliveryIntTestFixture fixture;

    @Autowired
    private JobService jobService;

    @Autowired
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @Autowired
    private TriggerDeliveryService triggerDeliveryService;

    @AfterEach
    void afterEach() {
        fixture.clear();
    }

    @Test
    void testCreateJobsOnce() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution repeatedTriggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        FileEntry repeatedOutputFileEntry = repeatedTriggerExecution.getOutput();

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
        assertThat(triggerDeliveryFacade.createJobs(repeatedTriggerExecution, DELIVERY_ID)).isFalse();

        List<Long> jobIds = fixture.getJobIds();

        assertThat(jobIds).hasSize(1);
        assertThat(fixture.getRecordedStarts()).containsExactly(new RecordedStart(jobIds.getFirst(), true));

        TriggerExecution storedTriggerExecution = fixture.getStoredTriggerExecution(triggerExecution);
        TriggerExecution storedRepeatedTriggerExecution = fixture.getStoredTriggerExecution(repeatedTriggerExecution);

        assertThat(storedTriggerExecution.getJobIds()).isEqualTo(jobIds);
        assertThat(storedRepeatedTriggerExecution.getJobIds()).isEmpty();
        assertThat(storedRepeatedTriggerExecution.getOutput()).isNull();
        assertThat(fixture.isOutputFilePresent(repeatedOutputFileEntry)).isFalse();
        assertThat(storedRepeatedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
    }

    @RepeatedTest(5)
    void testCreateJobsConcurrently() throws Exception {
        List<TriggerExecution> triggerExecutions = new ArrayList<>();

        for (int index = 0; index < 8; index++) {
            triggerExecutions.add(fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT));
        }

        List<Boolean> results = fixture.createJobsConcurrently(triggerExecutions, DELIVERY_ID);

        assertThat(results).containsOnlyOnce(true);

        List<Long> jobIds = fixture.getJobIds();

        assertThat(jobIds).hasSize(1);
        assertThat(fixture.countRows("trigger_delivery")).isEqualTo(1);
        assertThat(fixture.countRows("trigger_execution_job")).isEqualTo(1);
        assertThat(fixture.getRecordedStarts()).containsExactly(new RecordedStart(jobIds.getFirst(), true));
        assertThat(triggerExecutions)
            .extracting(fixture::getStoredTriggerExecution)
            .extracting(TriggerExecution::getStatus)
            .containsOnly(TriggerExecution.Status.COMPLETED);
    }

    @Test
    void testStartAndDeleteTriggerDeliveries() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        Instant later = Instant.now()
            .plusSeconds(1);

        assertThat(triggerDeliveryService.getTriggerDeliveriesToStart(later, 10))
            .extracting(TriggerDelivery::getTriggerExecutionId)
            .containsExactly(getId(triggerExecution));
        assertThat(triggerDeliveryService.deleteTriggerDeliveries(later)).isZero();

        List<Long> jobIds = fixture.getJobIds();

        jobService.setStatusToStarted(jobIds.getFirst());

        assertThat(triggerDeliveryService.getTriggerDeliveriesToStart(later, 10)).isEmpty();
        assertThat(triggerDeliveryService.deleteTriggerDeliveries(later)).isEqualTo(1);
        assertThat(fixture.countRows("trigger_delivery")).isZero();
    }
}
