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
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

/**
 * Rejects a write made from an out-of-date copy of a job, as the versioned writes of the JDBC repository do, so
 * concurrent writers of a job race here as they do in production.
 *
 * @author Ivica Cardic
 */
public class VersionedInMemoryJobRepository extends InMemoryJobRepository {

    private static final String VERSION = "version";

    public VersionedInMemoryJobRepository(
        InMemoryTaskExecutionRepository inMemoryTaskExecutionRepository, ObjectMapper objectMapper) {

        super(inMemoryTaskExecutionRepository, objectMapper);
    }

    @Override
    public synchronized Job save(Job job) {
        if (!job.isNew()) {
            Optional<Job> storedJob = findById(job.getId());

            if (storedJob.isPresent() && storedJob.get()
                .getVersion() != job.getVersion()) {

                throw new OptimisticLockingFailureException("Job %d was updated concurrently".formatted(job.getId()));
            }
        }

        ReflectionTestUtils.setField(job, VERSION, job.getVersion() + 1);

        return super.save(job);
    }

    @Override
    public synchronized int updateStatusAndClearEndDateIfCurrentStatus(long id, int currentStatus, int newStatus) {
        Optional<Job> storedJob = findById(id);

        if (storedJob.isEmpty() || storedJob.get()
            .getStatus()
            .ordinal() != currentStatus) {

            return 0;
        }

        Job job = storedJob.get();

        job.setEndDate(null);
        job.setStatus(Job.Status.values()[newStatus]);

        save(job);

        return 1;
    }
}
