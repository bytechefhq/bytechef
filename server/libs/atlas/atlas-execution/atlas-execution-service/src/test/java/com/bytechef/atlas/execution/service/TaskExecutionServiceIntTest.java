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

package com.bytechef.atlas.execution.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.config.AtlasExecutionServiceIntTestConfiguration;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AtlasExecutionServiceIntTestConfiguration.class)
public class TaskExecutionServiceIntTest {

    private static final int CONCURRENT_UPDATES = 4;
    private static final Instant NOW = Instant.now();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    public void testCancelIfUnfinishedCancelsStartedTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.STARTED));

        assertThat(taskExecutionService.cancelIfUnfinished(taskExecutionId)).isTrue();

        TaskExecution persistedTaskExecution = getPersistedTaskExecution(taskExecutionId);

        assertThat(persistedTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.CANCELLED);
        assertThat(persistedTaskExecution.getEndDate()).isNotNull();

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCancelIfUnfinishedLeavesCompletedTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.COMPLETED));

        TaskExecution taskExecution = getPersistedTaskExecution(taskExecutionId);

        assertThat(taskExecutionService.cancelIfUnfinished(taskExecutionId)).isFalse();

        TaskExecution persistedTaskExecution = getPersistedTaskExecution(taskExecutionId);

        assertThat(persistedTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.COMPLETED);
        assertThat(persistedTaskExecution.getEndDate()).isNull();
        assertThat(persistedTaskExecution.getLastModifiedDate()).isEqualTo(taskExecution.getLastModifiedDate());

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCancelIfUnfinishedWaitsForConcurrentRowLockAndSeesItsCommit() throws Exception {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.STARTED));

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        CountDownLatch lockedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<?> lockHolderFuture = executorService.submit(() -> transactionTemplate.executeWithoutResult(
                transactionStatus -> {
                    jdbcTemplate.queryForObject(
                        "SELECT id FROM task_execution WHERE id = ? FOR UPDATE", Long.class, taskExecutionId);
                    jdbcTemplate.update(
                        "UPDATE task_execution SET status = ? WHERE id = ?", TaskExecution.Status.COMPLETED.ordinal(),
                        taskExecutionId);

                    lockedLatch.countDown();

                    awaitLatch(releaseLatch);
                }));

            assertThat(lockedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            Future<Boolean> cancelFuture = executorService.submit(
                () -> taskExecutionService.cancelIfUnfinished(taskExecutionId));

            assertThatThrownBy(() -> cancelFuture.get(1, TimeUnit.SECONDS))
                .as("cancelIfUnfinished must block on the row lock held by the concurrent transaction")
                .isInstanceOf(TimeoutException.class);

            releaseLatch.countDown();

            lockHolderFuture.get(30, TimeUnit.SECONDS);

            assertThat(cancelFuture.get(30, TimeUnit.SECONDS))
                .as("cancelIfUnfinished must see the status committed by the transaction it waited for")
                .isFalse();
        }

        assertThat(getPersistedTaskExecution(taskExecutionId).getStatus())
            .isEqualTo(TaskExecution.Status.COMPLETED);

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testGetTaskPathIsTheSameAfterARestart() {
        long jobId = saveJob();

        List<String> taskPaths = saveLoopAndGetTaskPaths(jobId);

        assertThat(taskPaths).containsExactly("1:task1/0:child0:1/1:child1:1", "1:task1/0:child0:2/1:child1:1");
        assertThat(saveLoopAndGetTaskPaths(jobId)).isEqualTo(taskPaths);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        WorkflowConstants.BRANCH_INDEX, WorkflowConstants.ITERATION_INDEX
    })
    public void testAParallelRoundIsTheSameAfterARestartWhateverItsOrder(String indexParameter) {
        long jobId = saveJob();

        Map<Integer, Long> firstRunIds = saveParallelRounds(jobId, indexParameter, 0, 1, 2);
        Map<Integer, Long> secondRunIds = saveParallelRounds(jobId, indexParameter, 2, 0, 1);

        for (int index = 0; index < 3; index++) {
            String taskPath = taskExecutionService.getTaskPath(firstRunIds.get(index));

            assertThat(taskPath).isEqualTo("1:task1/2:child2:" + (index + 1));
            assertThat(taskExecutionService.getTaskPath(secondRunIds.get(index))).isEqualTo(taskPath);
            assertThat(getEarlierTaskExecutionIds(secondRunIds.get(index), jobId))
                .containsExactly(firstRunIds.get(index));
        }
    }

    @Test
    public void testGetEarlierTaskExecutionIdsReturnsTheRetriesOfAParallelRound() {
        long jobId = saveJob();
        long mapId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        long firstAttemptId = saveParallelChild(jobId, mapId, WorkflowConstants.ITERATION_INDEX, 0, 0);

        // more than one page of other rounds between the attempts

        for (int index = 1; index <= 250; index++) {
            saveParallelChild(jobId, mapId, WorkflowConstants.ITERATION_INDEX, index, 0);
        }

        long secondAttemptId = saveParallelChild(jobId, mapId, WorkflowConstants.ITERATION_INDEX, 0, 1);

        assertThat(taskExecutionService.getTaskPath(secondAttemptId))
            .isEqualTo(taskExecutionService.getTaskPath(firstAttemptId));

        long restartedId = saveParallelRounds(jobId, WorkflowConstants.ITERATION_INDEX, 1, 0).get(0);

        assertThat(getEarlierTaskExecutionIds(restartedId, jobId)).containsExactly(secondAttemptId, firstAttemptId);
    }

    @Test
    public void testSaveHeartbeatsKeepsTheLatestHeartbeat() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.STARTED));

        taskExecutionService.saveHeartbeats(List.of(taskExecutionId), List.of(), NOW.minusSeconds(10));

        // a coordinator that falls behind saves an older one

        taskExecutionService.saveHeartbeats(List.of(taskExecutionId), List.of(), NOW.minusSeconds(600));

        assertThat(taskExecutionService.claimLostTaskExecutions(NOW.minusSeconds(300)))
            .extracting(TaskExecution::getId)
            .doesNotContain(taskExecutionId);
    }

    @Test
    public void testGetEarlierTaskExecutionIdsReturnsTheSameRoundOfTheEarlierRuns() {
        long jobId = saveJob();

        List<Long> firstRunIds = saveLoopWithRetries(jobId);
        List<Long> secondRunIds = saveLoopWithRetries(jobId);

        // the rounds of one run and the runs of another job are not earlier runs

        long otherJobId = saveJob();

        List<Long> otherRunIds = saveLoopWithRetries(otherJobId);

        assertThat(getEarlierTaskExecutionIds(firstRunIds.get(3), jobId)).isEmpty();
        assertThat(getEarlierTaskExecutionIds(otherRunIds.get(3), otherJobId)).isEmpty();

        // the rounds are 0, 1 with its retry 2, and 3

        assertThat(getEarlierTaskExecutionIds(secondRunIds.get(0), jobId)).containsExactly(firstRunIds.get(0));
        assertThat(getEarlierTaskExecutionIds(secondRunIds.get(1), jobId)).containsExactly(
            firstRunIds.get(2), firstRunIds.get(1));
        assertThat(getEarlierTaskExecutionIds(secondRunIds.get(2), jobId)).containsExactly(
            secondRunIds.get(1), firstRunIds.get(2), firstRunIds.get(1));
        assertThat(getEarlierTaskExecutionIds(secondRunIds.get(3), jobId)).containsExactly(firstRunIds.get(3));

        assertThat(taskExecutionService.getEarlierTaskExecutionIds(otherRunIds.get(3), List.of(otherJobId, jobId)))
            .containsExactly(secondRunIds.get(3), firstRunIds.get(3));
    }

    @Test
    public void testClaimLostTaskExecutionsReturnsATaskExecutionWithoutARecentHeartbeatOnce() {
        long jobId = saveJob();
        long aliveTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        long lostTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        long unmonitoredTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        taskExecutionService.saveHeartbeats(List.of(lostTaskExecutionId), List.of(), NOW.minusSeconds(600));
        taskExecutionService.saveHeartbeats(List.of(aliveTaskExecutionId), List.of(), NOW.minusSeconds(10));

        assertThat(claimLostTaskExecutionIds(jobId)).containsExactly(lostTaskExecutionId)
            .doesNotContain(unmonitoredTaskExecutionId);
        assertThat(claimLostTaskExecutionIds(jobId)).isEmpty();
    }

    @Test
    public void testClaimLostTaskExecutionsSkipsEndedTaskExecutions() {
        long jobId = saveJob();
        long completedTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        long finishedTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        long cancelledTaskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.CANCELLED));

        taskExecutionService.saveHeartbeats(
            List.of(completedTaskExecutionId, finishedTaskExecutionId, cancelledTaskExecutionId), List.of(),
            NOW.minusSeconds(600));
        taskExecutionService.saveHeartbeats(List.of(), List.of(finishedTaskExecutionId), NOW.minusSeconds(570));

        taskExecutionService.update(completedTaskExecutionId, taskExecution -> {
            taskExecution.setEndDate(NOW.minusSeconds(590));
            taskExecution.setStatus(TaskExecution.Status.COMPLETED);
        });

        assertThat(claimLostTaskExecutionIds(jobId)).isEmpty();
    }

    @Test
    public void testClaimLostTaskExecutionsReturnsATaskExecutionThatWentOnAfterAPause() {
        long jobId = saveJob();
        long taskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.COMPLETED));

        taskExecutionService.update(
            taskExecutionId, taskExecution -> taskExecution.setEndDate(NOW.minusSeconds(3600)));
        taskExecutionService.saveHeartbeats(List.of(taskExecutionId), List.of(), NOW.minusSeconds(600));

        assertThat(claimLostTaskExecutionIds(jobId)).containsExactly(taskExecutionId);
    }

    @Test
    public void testClaimLostTaskExecutionsSkipsJobsThatDoNotRun() {
        long jobId = saveJob();
        long taskExecutionId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        taskExecutionService.saveHeartbeats(List.of(taskExecutionId), List.of(), NOW.minusSeconds(600));

        jdbcTemplate.update("UPDATE job SET status = ? WHERE id = ?", Job.Status.STOPPED.ordinal(), jobId);

        assertThat(claimLostTaskExecutionIds(jobId)).isEmpty();
    }

    @Test
    public void testCompleteIfNotCancelledLeavesFailedTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.FAILED));

        assertThat(taskExecutionService.completeIfNotCancelled(taskExecutionId)).isFalse();

        assertThat(getPersistedTaskExecution(taskExecutionId).getStatus()).isEqualTo(TaskExecution.Status.FAILED);

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCompleteIfNotCancelledCompletesStartedTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.STARTED));

        assertThat(taskExecutionService.completeIfNotCancelled(taskExecutionId)).isTrue();

        assertThat(getPersistedTaskExecution(taskExecutionId).getStatus())
            .isEqualTo(TaskExecution.Status.COMPLETED);

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCompleteIfNotCancelledLeavesCancelledTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.CANCELLED));

        TaskExecution taskExecution = getPersistedTaskExecution(taskExecutionId);

        assertThat(taskExecutionService.completeIfNotCancelled(taskExecutionId)).isFalse();

        TaskExecution persistedTaskExecution = getPersistedTaskExecution(taskExecutionId);

        assertThat(persistedTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.CANCELLED);
        assertThat(persistedTaskExecution.getLastModifiedDate()).isEqualTo(taskExecution.getLastModifiedDate());

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCompleteIfNotCancelledCompletesAlreadyCompletedTaskExecution() {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.COMPLETED));

        assertThat(taskExecutionService.completeIfNotCancelled(taskExecutionId)).isTrue();

        assertThat(getPersistedTaskExecution(taskExecutionId).getStatus())
            .isEqualTo(TaskExecution.Status.COMPLETED);

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testUpdateKeepsStartDateOfClaimedTaskExecution() {
        Instant startDate = Instant.parse("2026-09-25T10:00:00Z");

        TaskExecution claimedTaskExecution = TaskExecution.builder()
            .jobId(saveJob())
            .startDate(startDate)
            .status(TaskExecution.Status.COMPLETED)
            .taskNumber(1)
            .workflowTask(newWorkflowTask("task1"))
            .build();

        long taskExecutionId = getId(taskExecutionRepository.save(claimedTaskExecution));

        TaskExecution completedTaskExecution = getPersistedTaskExecution(taskExecutionId);

        completedTaskExecution.setStartDate(null);
        completedTaskExecution.setStatus(TaskExecution.Status.COMPLETED);

        taskExecutionService.update(completedTaskExecution);

        assertThat(completedTaskExecution.getStartDate()).isEqualTo(startDate);
        assertThat(getPersistedTaskExecution(taskExecutionId).getStartDate()).isEqualTo(startDate);

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testUpdateWithModifierKeepsEveryConcurrentUpdate() throws Exception {
        long taskExecutionId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.STARTED));

        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<TaskExecution>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(CONCURRENT_UPDATES)) {
            for (int index = 0; index < CONCURRENT_UPDATES; index++) {
                String branchName = "branch_" + index;

                futures.add(executorService.submit(() -> {
                    awaitLatch(startLatch);

                    return taskExecutionService.update(
                        taskExecutionId, lockedTaskExecution -> appendBranchName(lockedTaskExecution, branchName));
                }));
            }

            startLatch.countDown();

            for (Future<TaskExecution> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        }

        FileEntry output = Validate.notNull(getPersistedTaskExecution(taskExecutionId).getOutput(), "output");

        assertThat(output.getName()
            .split(",")).containsExactlyInAnyOrder("branch_0", "branch_1", "branch_2", "branch_3");

        assertRowLockReleased(taskExecutionId);
    }

    @Test
    public void testCountJobTaskExecutionsCountsOnlyLatestAttempts() {
        long jobId = saveJob();

        saveTaskExecution(jobId, TaskExecution.Status.COMPLETED);

        TaskExecution failedAttempt = TaskExecution.builder()
            .error(new ExecutionError("failed", List.of()))
            .jobId(jobId)
            .maxRetries(1)
            .retryAttempts(0)
            .status(TaskExecution.Status.FAILED)
            .taskNumber(2)
            .workflowTask(newWorkflowTask("retried"))
            .build();

        taskExecutionRepository.save(failedAttempt);

        TaskExecution retryAttempt = TaskExecution.builder()
            .jobId(jobId)
            .maxRetries(1)
            .retryAttempts(1)
            .status(TaskExecution.Status.COMPLETED)
            .taskNumber(2)
            .workflowTask(newWorkflowTask("retried"))
            .build();

        taskExecutionRepository.save(retryAttempt);

        long supersededId = getId(saveTaskExecution(jobId, TaskExecution.Status.COMPLETED));

        assertThat(taskExecutionService.countJobTaskExecutions(jobId, List.of()))
            .as("the retried failed attempt is not a latest attempt")
            .isEqualTo(3L);
        assertThat(taskExecutionService.countJobTaskExecutions(jobId, List.of(supersededId)))
            .as("superseded rows are excluded as well")
            .isEqualTo(2L);
    }

    @Test
    public void testFetchLastCancelledLeafJobTaskExecutionReadsLastCancelledLeafRow() {
        long jobId = saveJob();

        saveTaskExecution(jobId, TaskExecution.Status.CANCELLED);

        TaskExecution cancelledParent = saveTaskExecution(jobId, TaskExecution.Status.CANCELLED);

        long cancelledLeafId = getId(saveChild(jobId, getId(cancelledParent), 1, TaskExecution.Status.CANCELLED));

        saveTaskExecution(jobId, TaskExecution.Status.COMPLETED);

        assertThat(taskExecutionService.fetchLastCancelledLeafJobTaskExecution(jobId))
            .hasValueSatisfying(taskExecution -> assertThat(taskExecution.getId()).isEqualTo(cancelledLeafId));
    }

    @Test
    public void testFetchLastStartedJobTaskExecutionReadsLastStartedRow() {
        long jobId = saveJob();

        long lastStartedId = getId(saveStartedTaskExecution(jobId, Instant.parse("2026-09-25T10:00:05Z")));

        saveStartedTaskExecution(jobId, Instant.parse("2026-09-25T10:00:00Z"));
        saveTaskExecution(jobId, TaskExecution.Status.CREATED);

        assertThat(taskExecutionService.fetchLastStartedJobTaskExecution(jobId))
            .hasValueSatisfying(taskExecution -> assertThat(taskExecution.getId()).isEqualTo(lastStartedId));
    }

    @Test
    public void testGetChildCountsReadsGroupedCountsPerParent() {
        long jobId = saveJob();

        long firstParentId = saveParentWithChildren(jobId, 0, 1);
        long secondParentId = saveParentWithChildren(jobId, 0);

        assertThat(taskExecutionService.getChildCounts(List.of(firstParentId, secondParentId)))
            .isEqualTo(Map.of(firstParentId, 2L, secondParentId, 1L));
    }

    @Test
    public void testGetIterationCountsReadsGroupedIterationStartCountsPerParent() {
        long jobId = saveJob();

        long firstParentId = saveParentWithChildren(jobId, 0, 1);
        long secondParentId = saveParentWithChildren(jobId, 0, 1, 0, 1);

        assertThat(taskExecutionService.getIterationCounts(List.of(firstParentId, secondParentId)))
            .isEqualTo(Map.of(firstParentId, 1L, secondParentId, 2L));
    }

    @Test
    public void testGetIterationCountsAddTheLeadingIteration() {
        long jobId = saveJob();

        long firstParentId = saveParentWithChildren(jobId, 0, 1);
        long secondParentId = saveParentWithChildren(jobId, 1, 0, 1, 0, 1);
        long thirdParentId = saveParentWithChildren(jobId, 1);

        assertThat(taskExecutionService.getIterationCounts(List.of(firstParentId, secondParentId, thirdParentId)))
            .isEqualTo(Map.of(firstParentId, 1L, secondParentId, 3L, thirdParentId, 1L));
    }

    @Test
    public void testGetParentIterationStartTaskExecutionsReadsTaskNumberZeroRowsAtOffset() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 0, 1, 0, 1, 0, 1, 0);

        assertThat(taskExecutionService.getParentIterationStartTaskExecutions(parentId, 1, 2))
            .extracting(TaskExecution::getId)
            .containsExactly(children.get(2)
                .getId(),
                children.get(4)
                    .getId());
    }

    @Test
    public void testGetParentTaskExecutionsBetweenReadsHalfOpenRange() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 1, 2, 3, 4);

        assertThat(taskExecutionService.getParentTaskExecutionsBetween(parentId, children.get(1), children.get(3)))
            .extracting(TaskExecution::getId)
            .containsExactly(children.get(1)
                .getId(),
                children.get(2)
                    .getId());
    }

    @Test
    public void testGetParentTaskExecutionsFromReadsOpenEndedRange() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 1, 2, 3, 4);

        assertThat(taskExecutionService.getParentTaskExecutionsFrom(parentId, children.get(1)))
            .extracting(TaskExecution::getId)
            .containsExactly(children.get(1)
                .getId(),
                children.get(2)
                    .getId(),
                children.get(3)
                    .getId());
    }

    @Test
    public void testGetTaskExecutionsKeepsRequestedOrder() {
        long jobId = saveJob();

        long firstId = getId(saveTaskExecution(jobId, TaskExecution.Status.COMPLETED));
        long secondId = getId(saveTaskExecution(jobId, TaskExecution.Status.COMPLETED));

        assertThat(taskExecutionService.getTaskExecutions(List.of(secondId, firstId)))
            .extracting(TaskExecution::getId)
            .containsExactly(secondId, firstId);
    }

    @Test
    public void testGetTaskExecutionsSkipsIdsThatAreNotFound() {
        long secondId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.COMPLETED));

        assertThat(taskExecutionService.getTaskExecutions(List.of(-1L, secondId)))
            .extracting(TaskExecution::getId)
            .containsExactly(secondId);
    }

    @Test
    public void testGetTaskExecutionsQueriesEachIdOnce() {
        long firstId = getId(saveTaskExecution(saveJob(), TaskExecution.Status.COMPLETED));

        assertThat(taskExecutionService.getTaskExecutions(List.of(firstId, firstId)))
            .extracting(TaskExecution::getId)
            .containsExactly(firstId, firstId);
    }

    @Test
    public void testGetIterationIndexIsZeroBasedCount() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 0, 1, 0, 1, 0, 1);

        assertThat(taskExecutionService.getIterationIndex(children.get(4))).isEqualTo(2);
        assertThat(taskExecutionService.getIterationIndex(children.get(5))).isEqualTo(2);
    }

    @Test
    public void testGetIterationIndexCountsTheLeadingIteration() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 1, 0, 1);

        assertThat(taskExecutionService.getIterationIndex(children.get(0))).isZero();
        assertThat(taskExecutionService.getIterationIndex(children.get(1))).isEqualTo(1);
    }

    @Test
    public void testGetChildIndexIsZeroBasedPosition() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 1, 2, 3, 4);

        assertThat(taskExecutionService.getChildIndex(children.get(0))).isZero();
        assertThat(taskExecutionService.getChildIndex(children.get(3))).isEqualTo(3);
    }

    @Test
    public void testFetchTaskExecutionIsEmptyForMissingRow() {
        assertThat(taskExecutionService.fetchTaskExecution(-1L)).isEmpty();
    }

    @Test
    public void testGetJobTopLevelTaskExecutionsReadsOnlyTopLevelRows() {
        long jobId = saveJob();

        long topLevelId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        saveChildren(jobId, topLevelId, 1, 2);

        long secondTopLevelId = getId(saveTaskExecution(jobId, TaskExecution.Status.CREATED));

        assertThat(taskExecutionService.getJobTopLevelTaskExecutions(jobId))
            .extracting(TaskExecution::getId)
            .containsExactly(topLevelId, secondTopLevelId);
    }

    @Test
    public void testGetParentTaskExecutionsUsesPageOffset() {
        long jobId = saveJob();
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        List<TaskExecution> children = saveChildren(jobId, parentId, 1, 2, 3, 4, 5);

        assertThat(taskExecutionService.getParentTaskExecutions(parentId, 1, 2))
            .extracting(TaskExecution::getId)
            .containsExactly(children.get(2)
                .getId(),
                children.get(3)
                    .getId());
    }

    private static void appendBranchName(TaskExecution taskExecution, String branchName) {
        FileEntry output = taskExecution.getOutput();

        String branchNames = output == null ? branchName : output.getName() + "," + branchName;

        try {
            Thread.sleep(100);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }

        taskExecution.setOutput(new FileEntry(branchNames, "memory://outputs"));
    }

    private void assertRowLockReleased(long taskExecutionId) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        Long lockedId = transactionTemplate.execute(transactionStatus -> jdbcTemplate.queryForObject(
            "SELECT id FROM task_execution WHERE id = ? FOR UPDATE NOWAIT", Long.class, taskExecutionId));

        assertThat(lockedId).isEqualTo(taskExecutionId);
    }

    private static void awaitLatch(CountDownLatch countDownLatch) {
        try {
            if (!countDownLatch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the latch");
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private List<Long> claimLostTaskExecutionIds(long jobId) {
        return taskExecutionService.claimLostTaskExecutions(NOW.minusSeconds(300))
            .stream()
            .filter(taskExecution -> Objects.equals(taskExecution.getJobId(), jobId))
            .map(TaskExecution::getId)
            .toList();
    }

    private List<Long> getEarlierTaskExecutionIds(long id, long jobId) {
        return taskExecutionService.getEarlierTaskExecutionIds(id, List.of(jobId));
    }

    private List<Long> saveLoopWithRetries(long jobId) {
        long loopId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        List<Long> ids = new ArrayList<>();

        for (int retryAttempts : List.of(0, 0, 1, 0)) {
            TaskExecution taskExecution = TaskExecution.builder()
                .jobId(jobId)
                .parentId(loopId)
                .retryAttempts(retryAttempts)
                .status(TaskExecution.Status.FAILED)
                .taskNumber(0)
                .workflowTask(newWorkflowTask("child0"))
                .build();

            ids.add(getId(taskExecutionRepository.save(taskExecution)));
        }

        return ids;
    }

    /**
     * Saves the second task of the rounds of a Map or a Fork/Join, in the order in which their first task ended.
     */
    private Map<Integer, Long> saveParallelRounds(long jobId, String indexParameter, int... indexes) {
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        Map<Integer, Long> ids = new HashMap<>();

        for (int index : indexes) {
            ids.put(index, saveParallelChild(jobId, parentId, indexParameter, index, 0));
        }

        return ids;
    }

    private long saveParallelChild(
        long jobId, long parentId, String indexParameter, int index, int retryAttempts) {

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .parentId(parentId)
            .retryAttempts(retryAttempts)
            .status(TaskExecution.Status.FAILED)
            .taskNumber(2)
            .workflowTask(
                new WorkflowTask(
                    Map.of("name", "child2", "parameters", Map.of(indexParameter, index), "type", "test/v1/noop")))
            .build();

        return getId(taskExecutionRepository.save(taskExecution));
    }

    private List<String> saveLoopAndGetTaskPaths(long jobId) {
        long loopId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));
        List<String> taskPaths = new ArrayList<>();

        for (int round = 0; round < 2; round++) {
            long conditionId = getId(saveChild(jobId, loopId, 0, TaskExecution.Status.STARTED));

            taskPaths.add(
                taskExecutionService.getTaskPath(
                    getId(saveChild(jobId, conditionId, 1, TaskExecution.Status.STARTED))));
        }

        return taskPaths;
    }

    private static long getId(TaskExecution taskExecution) {
        return Validate.notNull(taskExecution.getId(), "id");
    }

    private TaskExecution getPersistedTaskExecution(long taskExecutionId) {
        return taskExecutionRepository.findById(taskExecutionId)
            .orElseThrow();
    }

    private static WorkflowTask newWorkflowTask(String name) {
        return new WorkflowTask(Map.of("name", name, "type", "test/v1/noop"));
    }

    private TaskExecution saveChild(long jobId, long parentId, int taskNumber, TaskExecution.Status status) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .parentId(parentId)
            .status(status)
            .taskNumber(taskNumber)
            .workflowTask(newWorkflowTask("child" + taskNumber))
            .build();

        taskExecution = taskExecutionRepository.save(taskExecution);

        return getPersistedTaskExecution(getId(taskExecution));
    }

    private List<TaskExecution> saveChildren(long jobId, long parentId, int... taskNumbers) {
        List<TaskExecution> children = new ArrayList<>();

        for (int taskNumber : taskNumbers) {
            children.add(saveChild(jobId, parentId, taskNumber, TaskExecution.Status.COMPLETED));
        }

        return children;
    }

    private long saveJob() {
        Job job = new Job();

        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId("demo:1234");

        job = jobRepository.save(job);

        return Validate.notNull(job.getId(), "id");
    }

    private long saveParentWithChildren(long jobId, int... taskNumbers) {
        long parentId = getId(saveTaskExecution(jobId, TaskExecution.Status.STARTED));

        saveChildren(jobId, parentId, taskNumbers);

        return parentId;
    }

    private TaskExecution saveStartedTaskExecution(long jobId, Instant startDate) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .startDate(startDate)
            .status(TaskExecution.Status.STARTED)
            .taskNumber(1)
            .workflowTask(newWorkflowTask("started"))
            .build();

        return taskExecutionRepository.save(taskExecution);
    }

    private TaskExecution saveTaskExecution(long jobId, TaskExecution.Status status) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .status(status)
            .taskNumber(1)
            .workflowTask(newWorkflowTask("task1"))
            .build();

        return taskExecutionRepository.save(taskExecution);
    }
}
