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

package com.bytechef.platform.workflow.execution.config;

import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * @author Ivica Cardic
 */
public class TriggerDeliveryIntTestFixture {

    private static final String CONTEXT_DIRECTORY = "outputs/workflow_contexts";
    private static final String OUTPUT_DIRECTORY = "outputs/workflow_trigger_executions";

    private final DataSource dataSource;
    private final FileStorageService fileStorageService;
    private final JdbcTemplate jdbcTemplate;
    private final List<Long> recordedRestartJobIds = new CopyOnWriteArrayList<>();
    private final List<RecordedStart> recordedStarts = new CopyOnWriteArrayList<>();
    private final TriggerDeliveryFacade triggerDeliveryFacade;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;

    @SuppressFBWarnings("EI")
    public TriggerDeliveryIntTestFixture(
        DataSource dataSource, FileStorageService fileStorageService, JdbcTemplate jdbcTemplate,
        TriggerDeliveryFacade triggerDeliveryFacade, TriggerExecutionService triggerExecutionService,
        TriggerFileStorage triggerFileStorage) {

        this.dataSource = dataSource;
        this.fileStorageService = fileStorageService;
        this.jdbcTemplate = jdbcTemplate;
        this.triggerDeliveryFacade = triggerDeliveryFacade;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerFileStorage = triggerFileStorage;
    }

    public void clear() {
        JdbcTestUtils.deleteFromTables(
            jdbcTemplate, "trigger_delivery", "trigger_execution_job", "trigger_execution", "principal_job",
            "context", "task_execution", "job");

        recordedRestartJobIds.clear();
        recordedStarts.clear();
    }

    public int countRows(String tableName) {
        return JdbcTestUtils.countRowsInTable(jdbcTemplate, tableName);
    }

    public List<Boolean> createJobsConcurrently(List<TriggerExecution> triggerExecutions, String deliveryId)
        throws Exception {

        CyclicBarrier cyclicBarrier = new CyclicBarrier(triggerExecutions.size());

        try (ExecutorService executorService = Executors.newFixedThreadPool(triggerExecutions.size())) {
            List<Future<Boolean>> futures = new ArrayList<>();

            for (TriggerExecution triggerExecution : triggerExecutions) {
                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(30, TimeUnit.SECONDS);

                    return triggerDeliveryFacade.createJobs(triggerExecution, deliveryId);
                }));
            }

            List<Boolean> results = new ArrayList<>();

            for (Future<Boolean> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }

            return results;
        }
    }

    public TriggerExecution createTriggerExecution(
        WorkflowExecutionId workflowExecutionId, @Nullable Object output) {

        TriggerExecution triggerExecution = TriggerExecution.builder()
            .status(TriggerExecution.Status.STARTED)
            .workflowExecutionId(workflowExecutionId)
            .workflowTrigger(
                new WorkflowTrigger(
                    Map.of("name", workflowExecutionId.getTriggerName(), "type", "webhook/v1/autoRespond")))
            .build();

        triggerExecution = triggerExecutionService.create(triggerExecution);

        return createMessage(triggerExecution, output);
    }

    public TriggerExecution createMessage(TriggerExecution triggerExecution, @Nullable Object output) {
        long id = getId(triggerExecution);

        TriggerExecution messageTriggerExecution = triggerExecutionService.getTriggerExecution(id);

        messageTriggerExecution.setJobIds(List.of());
        messageTriggerExecution.setOutput(
            output == null ? null : triggerFileStorage.storeTriggerExecutionOutput(id, output));
        messageTriggerExecution.setStatus(TriggerExecution.Status.STARTED);

        return messageTriggerExecution;
    }

    public List<Long> getJobIds() {
        return jdbcTemplate.queryForList("SELECT id FROM job ORDER BY id", Long.class);
    }

    public List<Long> getRecordedRestartJobIds() {
        return List.copyOf(recordedRestartJobIds);
    }

    public List<RecordedStart> getRecordedStarts() {
        return List.copyOf(recordedStarts);
    }

    public TriggerExecution getStoredTriggerExecution(TriggerExecution triggerExecution) {
        return triggerExecutionService.getTriggerExecution(getId(triggerExecution));
    }

    public boolean isContextFilePresent(FileEntry fileEntry) {
        return fileStorageService.fileExists(CONTEXT_DIRECTORY, fileEntry);
    }

    public boolean isOutputFilePresent(FileEntry fileEntry) {
        return fileStorageService.fileExists(OUTPUT_DIRECTORY, fileEntry);
    }

    @EventListener
    void onResumeJobEvent(ResumeJobEvent resumeJobEvent) {
        recordedRestartJobIds.add(resumeJobEvent.getJobId());
    }

    @EventListener
    void onStartJobEvent(StartJobEvent startJobEvent) {
        recordedStarts.add(new RecordedStart(startJobEvent.getJobId(), isJobCommitted(startJobEvent.getJobId())));
    }

    private boolean isJobCommitted(long jobId) {
        try (Connection connection = dataSource.getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement("SELECT id FROM job WHERE id = ?")) {

            preparedStatement.setLong(1, jobId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException sqlException) {
            throw new IllegalStateException(sqlException);
        }
    }

    public static long getId(TriggerExecution triggerExecution) {
        return Objects.requireNonNull(triggerExecution.getId());
    }

    public static WorkflowExecutionId getWorkflowExecutionId(String workflowUuid, String triggerName) {
        return WorkflowExecutionId.of(PlatformType.AUTOMATION, 9, workflowUuid, triggerName);
    }

    public record RecordedStart(long jobId, boolean jobCommitted) {
    }
}
