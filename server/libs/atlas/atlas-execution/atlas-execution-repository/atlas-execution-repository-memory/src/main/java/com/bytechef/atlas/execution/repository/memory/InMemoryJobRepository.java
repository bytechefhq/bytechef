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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.commons.util.RandomUtils;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public class InMemoryJobRepository implements JobRepository {

    private final ConcurrentHashMap<String, Job> cache = new ConcurrentHashMap<>();
    private final InMemoryTaskExecutionRepository inMemoryTaskExecutionRepository;
    private final ObjectMapper objectMapper;

    @SuppressFBWarnings("EI2")
    public InMemoryJobRepository(
        InMemoryTaskExecutionRepository inMemoryTaskExecutionRepository, ObjectMapper objectMapper) {

        this.inMemoryTaskExecutionRepository = inMemoryTaskExecutionRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public int countCompletedJobsToday() {
        throw new UnsupportedOperationException();
    }

    @Override
    public int countCompletedJobsYesterday() {
        throw new UnsupportedOperationException();
    }

    @Override
    public int countRunningJobs() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteById(Long id) {
        cache.remove(TenantCacheKeyUtils.getKey(id));
    }

    @Override
    public Iterable<Job> findAll() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Page<Job> findAll(Pageable pageable) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Job> findAllByIdIn(List<Long> ids) {
        return ids.stream()
            .map(id -> cache.get(TenantCacheKeyUtils.getKey(id)))
            .filter(Objects::nonNull)
            .map(this::copy)
            .toList();
    }

    @Override
    public List<Job> findAllByParentTaskExecutionIdIn(List<Long> parentTaskExecutionIds) {
        if (parentTaskExecutionIds.isEmpty()) {
            return List.of();
        }

        return cache.values()
            .stream()
            .filter(job -> {
                Long parentTaskExecutionId = job.getParentTaskExecutionId();

                return parentTaskExecutionId != null && parentTaskExecutionIds.contains(parentTaskExecutionId);
            })
            .map(this::copy)
            .toList();
    }

    @Override
    public List<Job> findAllByStatusAndLastModifiedDateBefore(int status, Instant lastModifiedDate) {
        return cache.values()
            .stream()
            .filter(job -> {
                Job.Status jobStatus = job.getStatus();

                return jobStatus != null && jobStatus.ordinal() == status && job.getLastModifiedDate() != null &&
                    job.getLastModifiedDate()
                        .isBefore(lastModifiedDate);
            })
            .map(this::copy)
            .toList();
    }

    @Override
    public List<Job> findAllByWorkflowId(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Long> findAllIdsByParentJobId(Long parentJobId) {
        List<Long> parentTaskExecutionIds = inMemoryTaskExecutionRepository.findAllByJobIdOrderByIdDesc(parentJobId)
            .stream()
            .map(TaskExecution::getId)
            .filter(Objects::nonNull)
            .toList();

        return cache.values()
            .stream()
            .filter(job -> {
                Long parentTaskExecutionId = job.getParentTaskExecutionId();

                return parentTaskExecutionId != null && parentTaskExecutionIds.contains(parentTaskExecutionId);
            })
            .map(Job::getId)
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    public List<Job> findAllUnfinishedByParentJobId(Long parentJobId, int limit) {
        List<Job> childJobs = findAllByIdIn(findAllIdsByParentJobId(parentJobId));

        return childJobs.stream()
            .filter(job -> switch (job.getStatus()) {
                case CREATED, STARTED, WAITING -> true;
                case CANCELLED, COMPLETED, FAILED, PAYMENT_REQUIRED, STOPPED -> false;
            })
            .sorted(Comparator.comparing(Job::getId))
            .limit(limit)
            .toList();
    }

    @Override
    public Optional<Job> findById(Long id) {
        return Optional.ofNullable(cache.get(TenantCacheKeyUtils.getKey(id)))
            .map(this::copy);
    }

    @Override
    public int updateStatusAndClearEndDateIfCurrentStatus(long id, int currentStatus, int newStatus) {
        int[] updatedCount = {
            0
        };

        cache.computeIfPresent(TenantCacheKeyUtils.getKey(id), (key, job) -> {
            Job.Status status = job.getStatus();

            if (status.ordinal() != currentStatus) {
                return job;
            }

            Job updatedJob = copy(job);

            updatedJob.setEndDate(null);
            updatedJob.setStatus(Job.Status.values()[newStatus]);
            updatedJob.setVersion(job.getVersion() + 1);

            updatedCount[0] = 1;

            return updatedJob;
        });

        return updatedCount[0];
    }

    @Override
    public int updateStatusToStartedIfCreated(long id, Instant startDate) {
        int[] updatedCount = {
            0
        };

        cache.computeIfPresent(TenantCacheKeyUtils.getKey(id), (key, job) -> {
            if (job.getStatus() != Job.Status.CREATED) {
                return job;
            }

            Job updatedJob = copy(job);

            updatedJob.setCurrentTask(0);
            updatedJob.setLastModifiedDate(startDate);
            updatedJob.setStartDate(startDate);
            updatedJob.setStatus(Job.Status.STARTED);
            updatedJob.setVersion(job.getVersion() + 1);

            updatedCount[0] = 1;

            return updatedJob;
        });

        return updatedCount[0];
    }

    @Override
    public Optional<Job> findLastJob() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Job> findTop1ByWorkflowIdOrderByIdDesc(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Job> findTop1ByWorkflowIdInOrderByIdDesc(List<String> workflowIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Job> findByTaskExecutionId(Long taskExecutionId) {
        return inMemoryTaskExecutionRepository.findById(taskExecutionId)
            .map(taskExecution -> cache.get(TenantCacheKeyUtils.getKey(taskExecution.getJobId())))
            .map(this::copy);
    }

    @Override
    public Job save(Job job) {
        if (job.isNew()) {
            job.setId(Math.abs(Math.max(RandomUtils.nextLong(), Long.MIN_VALUE + 1)));
        }

        // Emulate identical behaviour when storing in db by serialization and deserialization

        Job savedJob = cache.compute(TenantCacheKeyUtils.getKey(job.getId()), (key, storedJob) -> {
            if (storedJob != null && storedJob.getVersion() != job.getVersion()) {
                throw new OptimisticLockingFailureException(
                    "Job id=%s was updated concurrently".formatted(job.getId()));
            }

            Job updatedJob = copy(job);

            updatedJob.setVersion(job.getVersion() + 1);

            return updatedJob;
        });

        job.setVersion(savedJob.getVersion());

        return job;
    }

    private Job copy(Job job) {
        return objectMapper.readValue(objectMapper.writeValueAsString(job), Job.class);
    }
}
