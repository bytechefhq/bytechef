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

package com.bytechef.atlas.execution.repository.jdbc.migration;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Moves the jobs that wait for an approval, a timer or a called workflow from the status STOPPED, which they shared
 * with the jobs that a user stopped, to the status WAITING. The statuses and the metadata keys are written out here, so
 * a later change of the domain classes does not change what the migration does.
 *
 * @author Ivica Cardic
 */
class WaitingJobStatusMigrator {

    private static final Logger log = LoggerFactory.getLogger(WaitingJobStatusMigrator.class);

    private static final int BATCH_SIZE = 500;
    private static final int STATUS_STOPPED = 4;
    private static final int STATUS_WAITING = 7;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = JsonMapper.builder()
        .build();

    WaitingJobStatusMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    int migrate() {
        int movedJobCount = 0;
        long lastJobId = -1;

        while (true) {
            List<StoppedJob> stoppedJobs = jdbcTemplate.query(
                "SELECT id, metadata FROM job WHERE status = ? AND id > ? AND (metadata LIKE ? OR metadata LIKE ?) " +
                    "ORDER BY id LIMIT ?",
                (resultSet, rowNum) -> new StoppedJob(resultSet.getLong("id"), resultSet.getString("metadata")),
                STATUS_STOPPED, lastJobId, "%\"jobResumeId\"%", "%\"waitForApproval\"%", BATCH_SIZE);

            if (stoppedJobs.isEmpty()) {
                return movedJobCount;
            }

            movedJobCount += moveWaitingJobs(stoppedJobs);

            lastJobId = stoppedJobs.getLast()
                .id();
        }
    }

    private int moveWaitingJobs(List<StoppedJob> stoppedJobs) {
        List<Object[]> updateArguments = stoppedJobs.stream()
            .filter(this::isWaiting)
            .map(stoppedJob -> new Object[] {
                STATUS_WAITING, stoppedJob.id(), STATUS_STOPPED
            })
            .toList();

        if (!updateArguments.isEmpty()) {
            jdbcTemplate.batchUpdate(
                "UPDATE job SET status = ?, end_date = NULL WHERE id = ? AND status = ?", updateArguments);
        }

        return updateArguments.size();
    }

    /**
     * The status of the step that the job waits on tells nothing: it is stored as completed for the whole wait.
     */
    private boolean isWaiting(StoppedJob stoppedJob) {
        Map<String, Object> metadata;

        try {
            metadata = objectMapper.readValue(stoppedJob.metadata(), new TypeReference<>() {});
        } catch (JacksonException exception) {
            log.warn("Job id={} stays stopped, its metadata can not be read", stoppedJob.id(), exception);

            return false;
        }

        if (metadata == null) {
            return false;
        }

        if (Boolean.TRUE.equals(metadata.get("waitForApproval"))) {
            return true;
        }

        Object jobResumeId = metadata.get("jobResumeId");

        return jobResumeId != null && !Objects.equals(jobResumeId, metadata.get("consumedJobResumeId"));
    }

    private record StoppedJob(long id, String metadata) {
    }
}
