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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.commons.util.IdempotencyKeys;
import com.bytechef.commons.util.OptionalUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Transactional
public class JobServiceImpl implements JobService {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final JobRepository jobRepository;
    private final List<JobStartGuard> jobStartGuards;

    public JobServiceImpl(JobRepository jobRepository) {
        this(jobRepository, List.of());
    }

    @SuppressFBWarnings("EI2")
    public JobServiceImpl(JobRepository jobRepository, List<JobStartGuard> jobStartGuards) {
        this.jobRepository = jobRepository;
        this.jobStartGuards = jobStartGuards;
    }

    @Override
    public Job create(JobParametersDTO jobParametersDTO, Workflow workflow) {
        Assert.notNull(jobParametersDTO, "'jobParameters' must not be null");

        String workflowId = jobParametersDTO.getWorkflowId();

        Assert.notNull(workflow, String.format("Unknown workflow: %s", workflowId));

        validate(jobParametersDTO, workflow);

        Job job = getJob(jobParametersDTO, workflow);

        job = jobRepository.save(job);

        return job;
    }

    @Override
    public Job create(JobParametersDTO jobParametersDTO, Workflow workflow, LongConsumer jobCreatedCallback) {
        Job job = create(jobParametersDTO, workflow);

        jobCreatedCallback.accept(Objects.requireNonNull(job.getId(), "id"));

        return job;
    }

    @Override
    public void deleteJob(long id) {
        jobRepository.deleteById(id);
    }

    @Override
    public Optional<Job> fetchJob(Long id) {
        return jobRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Job> fetchLastJob() {
        return jobRepository.findLastJob();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Job> fetchLastWorkflowJob(String workflowId) {
        return jobRepository.findTop1ByWorkflowIdOrderByIdDesc(workflowId);
    }

    @Override
    public Optional<Job> fetchLastWorkflowJob(List<String> workflowIds) {
        return jobRepository.findTop1ByWorkflowIdInOrderByIdDesc(workflowIds);
    }

    @Override
    public Optional<Job> fetchTaskExecutionJob(long taskExecutionId) {
        return jobRepository.findByTaskExecutionId(taskExecutionId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getChildJobIds(long parentJobId) {
        return jobRepository.findAllIdsByParentJobId(parentJobId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Job> getChildJobs(List<Long> parentTaskExecutionIds) {
        return jobRepository.findAllByParentTaskExecutionIdIn(parentTaskExecutionIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Job getJob(long id) {
        return OptionalUtils.get(jobRepository.findById(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Job> getJobs(List<Long> ids) {
        return jobRepository.findAllByIdIn(ids);
    }

    @Override
    public List<Job> getStaleJobs(Job.Status status, Instant lastModifiedDateBefore) {
        return jobRepository.findAllByStatusAndLastModifiedDateBefore(status.ordinal(), lastModifiedDateBefore);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Job> getJobsPage(int pageNumber) {
        return jobRepository.findAll(PageRequest.of(pageNumber, DEFAULT_PAGE_SIZE));
    }

    @Override
    @Transactional(readOnly = true)
    public Job getTaskExecutionJob(long taskExecutionId) {
        return jobRepository
            .findByTaskExecutionId(taskExecutionId)
            .orElseThrow(
                () -> new IllegalArgumentException("Unable to locate job with taskExecutionId: " + taskExecutionId));
    }

    @Override
    public Job restartToStatusStarted(long id) {
        Job job = OptionalUtils.get(jobRepository.findById(id), String.format("Unknown job %s", id));

        Assert.isTrue(isRestartable(job), "can't restart job " + id + " as it is " + job.getStatus());
        Assert.isTrue(
            job.getParentTaskExecutionId() == null || job.getStatus() == Job.Status.STOPPED,
            "Can't restart failed subflow job " + id);

        SuspendedJobs.clearSuspends(job);

        job.setEndDate(null);

        // A restart of a FAILED or PAYMENT_REQUIRED job is a new run; a restart of a STOPPED job continues the old one.
        if (job.getStatus() == Job.Status.STOPPED) {
            job.setStatus(Job.Status.STARTED);
        } else {
            job.setError(null);
            job.setStartDate(Instant.now());

            setStatusToStartedOrPaymentRequired(job);
        }

        jobRepository.save(job);

        return job;
    }

    @Override
    public boolean tryClaimResume(Job job) {
        long jobId = Objects.requireNonNull(job.getId(), "id");

        return jobRepository.updateStatusAndClearEndDateIfCurrentStatus(
            jobId, Job.Status.WAITING.ordinal(), Job.Status.STARTED.ordinal()) == 1;
    }

    @Override
    public Optional<Job> setStatusToStarted(long id) {
        OptionalUtils.get(jobRepository.findById(id), String.format("Unknown job %s", id));

        if (jobRepository.updateStatusToStartedIfCreated(id, Instant.now()) == 0) {
            return Optional.empty();
        }

        Job job = getJob(id);

        // The guards run only after this call has won the update: a guard can use up a prepaid unit, and a
        // repeated start event must not use a second one.
        setStatusToStartedOrPaymentRequired(job);

        if (job.getStatus() == Job.Status.PAYMENT_REQUIRED) {
            jobRepository.save(job);
        }

        return Optional.of(job);
    }

    @Override
    public Job setStatusToStopped(long id) {
        Job job = OptionalUtils.get(jobRepository.findById(id), String.format("Unknown job %s", id));

        Job.Status status = job.getStatus();

        Assert.isTrue(
            status == Job.Status.CREATED || status == Job.Status.STARTED || status == Job.Status.WAITING,
            "Job id=" + id + " can not be stopped as it is " + status);

        if (status == Job.Status.WAITING) {
            SuspendedJobs.closeCancelledWait(job);
        }

        job.setEndDate(Instant.now());
        job.setStatus(status == Job.Status.CREATED ? Job.Status.CANCELLED : Job.Status.STOPPED);

        jobRepository.save(job);

        return job;
    }

    @Override
    public Job update(Job job) {
        return jobRepository.save(job);
    }

    private void setStatusToStartedOrPaymentRequired(Job job) {
        for (JobStartGuard jobStartGuard : jobStartGuards) {
            if (!jobStartGuard.tryStart(job)) {
                job.setEndDate(Instant.now());
                job.setStatus(Job.Status.PAYMENT_REQUIRED);

                return;
            }
        }

        job.setStatus(Job.Status.STARTED);
    }

    private static boolean isRestartable(Job job) {
        Job.Status status = job.getStatus();

        return status == Job.Status.STOPPED || status == Job.Status.FAILED || status == Job.Status.PAYMENT_REQUIRED;
    }

    private static Job getJob(JobParametersDTO jobParametersDTO, Workflow workflow) {
        Job job = new Job();

        String idempotencySeed = jobParametersDTO.getIdempotencySeed();

        job.setIdempotencySeed(idempotencySeed == null ? IdempotencyKeys.newSeed() : idempotencySeed);
        job.setInputs(jobParametersDTO.getInputs());
        job.setLabel(jobParametersDTO.getLabel() == null ? workflow.getLabel() : jobParametersDTO.getLabel());
        job.setMetadata(jobParametersDTO.getMetadata());
        job.setParentTaskExecutionId(jobParametersDTO.getParentTaskExecutionId());
        job.setPriority(jobParametersDTO.getPriority());
        job.setStatus(Job.Status.CREATED);
        job.setWebhooks(jobParametersDTO.getWebhooks());
        job.setWorkflowId(workflow.getId());

        return job;
    }

    private static void validate(JobParametersDTO jobParametersDTO, Workflow workflow) {
        // validate inputs

        Map<String, Object> inputs = jobParametersDTO.getInputs();

        for (Workflow.Input input : workflow.getInputs()) {
            if (input.required()) {
                Assert.isTrue(inputs.containsKey(input.name()), "Missing required param: " + input.name());
            }
        }

        // validate webhooks

        for (Job.Webhook webhook : jobParametersDTO.getWebhooks()) {
            Assert.notNull(webhook.type(), "must define 'type' on webhook");
            Assert.notNull(webhook.url(), "must define 'url' on webhook");
        }
    }
}
