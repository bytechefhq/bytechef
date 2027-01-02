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

package com.bytechef.atlas.execution.repository.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.dao.OptimisticLockingFailureException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class InMemoryJobRepositoryTest {

    private InMemoryJobRepository inMemoryJobRepository;
    private InMemoryTaskExecutionRepository inMemoryTaskExecutionRepository;

    @BeforeEach
    void beforeEach() {
        TenantContext.resetCurrentTenantId();

        inMemoryTaskExecutionRepository = new InMemoryTaskExecutionRepository();

        inMemoryJobRepository = new InMemoryJobRepository(
            inMemoryTaskExecutionRepository, JsonMapper.builder()
                .build());

        TenantContext.setCurrentTenantId("T");
    }

    @AfterEach
    void tearDown() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testFindAllByParentTaskExecutionIdIn() {
        long firstChildJobId = saveJob(101L);

        saveJob(102L);
        saveJob(null);

        List<Long> childJobIds = inMemoryJobRepository.findAllByParentTaskExecutionIdIn(List.of(101L, 103L))
            .stream()
            .map(Job::getId)
            .toList();

        assertEquals(List.of(firstChildJobId), childJobIds);
    }

    @Test
    void testFindAllByParentTaskExecutionIdInReturnsEmptyListForEmptyInput() {
        saveJob(101L);

        assertTrue(inMemoryJobRepository.findAllByParentTaskExecutionIdIn(List.of())
            .isEmpty());
    }

    @Test
    void testFindAllUnfinishedByParentJobId() {
        long parentJobId = saveJob(null);

        TaskExecution taskExecution = inMemoryTaskExecutionRepository.save(
            TaskExecution.builder()
                .jobId(parentJobId)
                .workflowTask(new WorkflowTask(Map.of("name", "subflow", "type", "subflow/v1")))
                .build());

        saveJob(taskExecution.getId(), Job.Status.COMPLETED);

        List<Long> unfinishedJobIds = List.of(
            saveJob(taskExecution.getId(), Job.Status.CREATED), saveJob(taskExecution.getId(), Job.Status.STARTED),
            saveJob(taskExecution.getId(), Job.Status.WAITING));

        List<Job> allJobs = inMemoryJobRepository.findAllUnfinishedByParentJobId(parentJobId, 10);
        List<Job> limitedJobs = inMemoryJobRepository.findAllUnfinishedByParentJobId(parentJobId, 2);

        assertEquals(
            unfinishedJobIds.stream()
                .sorted()
                .toList(),
            allJobs.stream()
                .map(Job::getId)
                .toList());
        assertEquals(2, limitedJobs.size());
    }

    @Test
    void testFindByIdReturnsACopyThatDoesNotChangeTheStoredJob() {
        long jobId = saveJob(101L);

        Job job = inMemoryJobRepository.findById(jobId)
            .orElseThrow();

        job.setStatus(Job.Status.STOPPED);

        assertEquals(Job.Status.STARTED, getStoredStatus(jobId));
    }

    @Test
    void testFindAllByIdInReturnsCopiesThatDoNotChangeTheStoredJobs() {
        long jobId = saveJob(101L);

        List<Job> jobs = inMemoryJobRepository.findAllByIdIn(List.of(jobId));

        jobs.getFirst()
            .setStatus(Job.Status.STOPPED);

        assertEquals(Job.Status.STARTED, getStoredStatus(jobId));
    }

    @Test
    void testFindAllByParentTaskExecutionIdInReturnsCopiesThatDoNotChangeTheStoredJobs() {
        long jobId = saveJob(101L);

        List<Job> jobs = inMemoryJobRepository.findAllByParentTaskExecutionIdIn(List.of(101L));

        jobs.getFirst()
            .setStatus(Job.Status.STOPPED);

        assertEquals(Job.Status.STARTED, getStoredStatus(jobId));
    }

    @Test
    void testSaveRejectsAStaleCopy() {
        long jobId = saveJob(101L);

        Job staleJob = getStoredJob(jobId);
        Job currentJob = getStoredJob(jobId);

        currentJob.setStatus(Job.Status.COMPLETED);

        inMemoryJobRepository.save(currentJob);

        staleJob.setStatus(Job.Status.STOPPED);

        assertThrows(OptimisticLockingFailureException.class, () -> inMemoryJobRepository.save(staleJob));
        assertEquals(Job.Status.COMPLETED, getStoredStatus(jobId));
    }

    @Test
    void testSaveAcceptsRepeatedSavesOfTheSameJob() {
        long jobId = saveJob(101L);

        Job job = getStoredJob(jobId);

        job.setStatus(Job.Status.STOPPED);

        inMemoryJobRepository.save(job);

        job.setStatus(Job.Status.COMPLETED);

        inMemoryJobRepository.save(job);

        assertEquals(Job.Status.COMPLETED, getStoredStatus(jobId));
    }

    @Test
    void testUpdateStatusAndClearEndDateIfCurrentStatusMakesEarlierCopiesStale() {
        long jobId = saveJob(101L);

        Job staleJob = getStoredJob(jobId);

        int updatedCount = inMemoryJobRepository.updateStatusAndClearEndDateIfCurrentStatus(
            jobId, Job.Status.STARTED.ordinal(), Job.Status.STOPPED.ordinal());

        assertEquals(1, updatedCount);
        assertThrows(OptimisticLockingFailureException.class, () -> inMemoryJobRepository.save(staleJob));
        assertEquals(Job.Status.STOPPED, getStoredStatus(jobId));
    }

    @Test
    void testUpdateStatusToStartedIfCreated() {
        long jobId = saveJob(101L, Job.Status.CREATED);

        Job staleJob = getStoredJob(jobId);

        Instant startDate = Instant.parse("2026-12-28T10:00:00Z");

        assertEquals(1, inMemoryJobRepository.updateStatusToStartedIfCreated(jobId, startDate));
        assertEquals(0, inMemoryJobRepository.updateStatusToStartedIfCreated(jobId, startDate.plusSeconds(1)));

        Job startedJob = getStoredJob(jobId);

        assertEquals(Job.Status.STARTED, startedJob.getStatus());
        assertEquals(0, startedJob.getCurrentTask());
        assertEquals(startDate, startedJob.getStartDate());
        assertEquals(startDate, startedJob.getLastModifiedDate());
        assertThrows(OptimisticLockingFailureException.class, () -> inMemoryJobRepository.save(staleJob));
    }

    private Job getStoredJob(long jobId) {
        return inMemoryJobRepository.findById(jobId)
            .orElseThrow();
    }

    private Job.Status getStoredStatus(long jobId) {
        Job storedJob = getStoredJob(jobId);

        return storedJob.getStatus();
    }

    private long saveJob(Long parentTaskExecutionId) {
        return saveJob(parentTaskExecutionId, Job.Status.STARTED);
    }

    private long saveJob(Long parentTaskExecutionId, Job.Status status) {
        Job job = new Job();

        job.setParentTaskExecutionId(parentTaskExecutionId);
        job.setStatus(status);
        job.setWorkflowId("demo:1234");

        Job savedJob = inMemoryJobRepository.save(job);

        return Objects.requireNonNull(savedJob.getId());
    }
}
