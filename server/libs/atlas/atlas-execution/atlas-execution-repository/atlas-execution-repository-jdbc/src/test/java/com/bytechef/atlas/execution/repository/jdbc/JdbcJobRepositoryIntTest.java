/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.atlas.execution.repository.jdbc;

import static java.time.temporal.ChronoUnit.DAYS;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.jdbc.config.WorkflowExecutionRepositoryIntTestConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/**
 * @author Arik Cohen
 * @author Ivica Cardic
 */
@SpringBootTest(classes = WorkflowExecutionRepositoryIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
public class JdbcJobRepositoryIntTest {

    @Autowired
    private JdbcJobRepository jobRepository;

    @Autowired
    private JdbcTaskExecutionRepository taskExecutionRepository;

    @AfterEach
    public void afterEach() {
        for (Job job : jobRepository.findAll()) {
            if (job.getParentTaskExecutionId() != null) {
                jobRepository.delete(job);
            }
        }

        taskExecutionRepository.deleteAll();
        jobRepository.deleteAll();
    }

    @Test
    public void testFindAllByParentTaskExecutionIdIn() {
        Job parentJob = jobRepository.save(getJob(Job.Status.STARTED));

        long parentJobId = Validate.notNull(parentJob.getId(), "id");

        long firstTaskExecutionId = saveTaskExecutionId(parentJobId);
        long secondTaskExecutionId = saveTaskExecutionId(parentJobId);
        long thirdTaskExecutionId = saveTaskExecutionId(parentJobId);

        long firstChildJobId = saveChildJobId(firstTaskExecutionId);

        saveChildJobId(secondTaskExecutionId);

        List<Long> childJobIds = jobRepository
            .findAllByParentTaskExecutionIdIn(List.of(firstTaskExecutionId, thirdTaskExecutionId))
            .stream()
            .map(Job::getId)
            .toList();

        Assertions.assertEquals(List.of(firstChildJobId), childJobIds);
    }

    @Test
    public void testFindAllByParentTaskExecutionIdInReturnsEmptyListForEmptyInput() {
        Assertions.assertTrue(jobRepository.findAllByParentTaskExecutionIdIn(List.of())
            .isEmpty());
    }

    @Test
    public void testFindAllUnfinishedByParentJobId() {
        Job parentJob = jobRepository.save(getJob(Job.Status.STARTED));

        long parentJobId = Validate.notNull(parentJob.getId(), "id");

        long taskExecutionId = saveTaskExecutionId(parentJobId);

        List<Long> unfinishedJobIds = new ArrayList<>();

        for (Job.Status status : Job.Status.values()) {
            long childJobId = saveChildJobId(taskExecutionId, status);

            if (status == Job.Status.CREATED || status == Job.Status.STARTED || status == Job.Status.WAITING) {
                unfinishedJobIds.add(childJobId);
            }
        }

        Assertions.assertEquals(unfinishedJobIds, getUnfinishedChildJobIds(parentJobId, 10));
        Assertions.assertEquals(unfinishedJobIds.subList(0, 2), getUnfinishedChildJobIds(parentJobId, 2));
    }

    @Test
    public void test1FindAll() {
        int pageTotal = jobRepository
            .findAll(PageRequest.of(0, JobRepository.DEFAULT_PAGE_SIZE))
            .getNumberOfElements();

        Job job = jobRepository.save(getJob(Job.Status.STARTED));

        Page<Job> page = jobRepository.findAll(PageRequest.of(0, JobRepository.DEFAULT_PAGE_SIZE));

        Assertions.assertEquals(pageTotal + 1, page.getNumberOfElements());

        Optional<Job> one = jobRepository.findById(Validate.notNull(job.getId(), "id"));

        Assertions.assertTrue(one.isPresent());
    }

    @Test
    public void testFindLastJob() {
        jobRepository.save(getJob(Job.Status.COMPLETED));

        Job lastJob = jobRepository.save(getJob(Job.Status.STARTED));

        Optional<Job> lastJobOptional = jobRepository.findLastJob();

        Assertions.assertTrue(lastJobOptional.isPresent());

        Job foundJob = lastJobOptional.get();

        Assertions.assertEquals(lastJob.getId(), foundJob.getId());
    }

    @Test
    public void testFindById() {
        Job job = jobRepository.save(getJob(Job.Status.CREATED));

        Optional<Job> jobOptional = jobRepository.findById(Validate.notNull(job.getId(), "id"));

        Assertions.assertTrue(jobOptional.isPresent());

        Job resultJob = jobOptional.get();

        resultJob.setId(null);
        resultJob.setStatus(Job.Status.FAILED);

        // test immutability
        Assertions.assertNotEquals(job.getStatus(), resultJob.getStatus());

        job = jobRepository.save(resultJob);

        jobOptional = jobRepository.findById(Validate.notNull(job.getId(), "id"));

        Assertions.assertTrue(jobOptional.isPresent());

        resultJob = jobOptional.get();

        Assertions.assertEquals(Job.Status.FAILED, resultJob.getStatus());
    }

    @Test
    public void testSaveOfAStaleJobFailsWithAnOptimisticLockingFailure() {
        long jobId = Validate.notNull(jobRepository.save(getJob(Job.Status.STOPPED))
            .getId(), "id");

        Job firstJob = jobRepository.findById(jobId)
            .orElseThrow();
        Job secondJob = jobRepository.findById(jobId)
            .orElseThrow();

        firstJob.setMetadata(Map.of("consumedBy", "first"));

        jobRepository.save(firstJob);

        secondJob.setMetadata(Map.of("consumedBy", "second"));

        Assertions.assertThrows(OptimisticLockingFailureException.class, () -> jobRepository.save(secondJob));

        Job storedJob = jobRepository.findById(jobId)
            .orElseThrow();

        Assertions.assertEquals("first", storedJob.getMetadata("consumedBy"));
    }

    @Test
    public void testCountCompletedJobsToday() {
        int countCompletedJobsToday = jobRepository.countCompletedJobsToday();

        Job job = jobRepository.save(getJob(Job.Status.CREATED));

        Instant now = Instant.now();

        job.setEndDate(now.minus(1, DAYS));

        jobRepository.save(job);

        for (int i = 0; i < 5; i++) {
            Job completedJobToday = jobRepository.save(getJob(Job.Status.COMPLETED));

            completedJobToday.setEndDate(Instant.now());

            jobRepository.save(completedJobToday);
        }

        Job runningJobToday = new Job();

        runningJobToday.setStatus(Job.Status.STARTED);
        runningJobToday.setWorkflowId("demo:1234");

        jobRepository.save(runningJobToday);

        // act
        int todayJobs = jobRepository.countCompletedJobsToday();

        // assert
        Assertions.assertEquals(countCompletedJobsToday + 5, todayJobs);
    }

    @Test
    public void testCountCompletedJobsYesterday() {
        int countCompletedJobsYesterday = jobRepository.countCompletedJobsYesterday();

        for (int i = 0; i < 5; i++) {
            Job completedJobYesterday = jobRepository.save(getJob(Job.Status.COMPLETED));

            Instant now = Instant.now();

            completedJobYesterday.setEndDate(now.minus(1, DAYS));

            jobRepository.save(completedJobYesterday);
        }

        Job runningJobYesterday = jobRepository.save(getJob(Job.Status.STARTED));

        jobRepository.save(runningJobYesterday);

        Job completedJobToday = new Job();

        completedJobToday.setId(null);
        completedJobToday.setStatus(Job.Status.COMPLETED);
        completedJobToday.setWorkflowId("demo:1234");

        completedJobToday = jobRepository.save(completedJobToday);

        completedJobToday.setEndDate(Instant.now());
        completedJobToday.setId(null);

        jobRepository.save(completedJobToday);

        // act
        int yesterdayJobs = jobRepository.countCompletedJobsYesterday();

        // assert
        Assertions.assertEquals(countCompletedJobsYesterday + 5, yesterdayJobs);
    }

    private List<Long> getUnfinishedChildJobIds(long parentJobId, int limit) {
        return jobRepository.findAllUnfinishedByParentJobId(parentJobId, limit)
            .stream()
            .map(Job::getId)
            .toList();
    }

    private long saveChildJobId(long parentTaskExecutionId) {
        return saveChildJobId(parentTaskExecutionId, Job.Status.COMPLETED);
    }

    private long saveChildJobId(long parentTaskExecutionId, Job.Status status) {
        Job childJob = getJob(status);

        childJob.setParentTaskExecutionId(parentTaskExecutionId);

        Job savedChildJob = jobRepository.save(childJob);

        return Validate.notNull(savedChildJob.getId(), "id");
    }

    private long saveTaskExecutionId(long jobId) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .workflowTask(new WorkflowTask(Map.of("name", "subflow", "type", "subflow/v1")))
            .build();

        TaskExecution savedTaskExecution = taskExecutionRepository.save(taskExecution);

        return Validate.notNull(savedTaskExecution.getId(), "id");
    }

    private static Job getJob(Job.Status status) {
        Job job = new Job();

        job.setStatus(status);
        job.setWorkflowId("demo:1234");

        return job;
    }
}
