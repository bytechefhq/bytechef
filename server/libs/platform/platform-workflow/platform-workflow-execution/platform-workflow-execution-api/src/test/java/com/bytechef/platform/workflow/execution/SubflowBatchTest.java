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

package com.bytechef.platform.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SubflowBatchTest {

    @Test
    void testPendingCreatesOnePendingEntryPerRequestInOrder() {
        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("b", "a", "c"));

        assertThat(subflowBatch.jobResumeId()).isEqualTo("resume-1");
        assertThat(subflowBatch.entries()
            .keySet()).containsExactly("b", "a", "c");
        assertThat(subflowBatch.entries()
            .values())
                .allSatisfy(entry -> assertThat(entry.state()).isEqualTo(SubflowBatch.State.PENDING));
    }

    @Test
    void testWithDoneIsIgnoredForAnEntryAlreadyDone() {
        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("a"))
            .withDone("a", 1L, Job.Status.COMPLETED, null)
            .withDone("a", 2L, Job.Status.FAILED, "boom");

        SubflowBatch.Entry entry = subflowBatch.entries()
            .get("a");

        assertThat(entry.childJobId()).isEqualTo(1L);
        assertThat(entry.childStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(entry.error()).isNull();
    }

    @Test
    void testWithChildJobIdKeepsADoneEntry() {
        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("a"))
            .withDone("a", 1L, Job.Status.COMPLETED, null)
            .withChildJobId("a", 9L);

        assertThat(subflowBatch.entries()
            .get("a")
            .childJobId()).isEqualTo(1L);
        assertThat(subflowBatch.entries()
            .get("a")
            .state()).isEqualTo(SubflowBatch.State.DONE);
    }

    @Test
    void testIsCompleteOnlyWhenEveryEntryIsDone() {
        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("a", "b"));

        assertThat(subflowBatch.isComplete()).isFalse();

        subflowBatch = subflowBatch.withDone("a", 1L, Job.Status.COMPLETED, null);

        assertThat(subflowBatch.isComplete()).isFalse();

        subflowBatch = subflowBatch.withDone("b", null, null, "failed to launch");

        assertThat(subflowBatch.isComplete()).isTrue();
    }

    @Test
    void testFetchIgnoresABatchOfAnEarlierSuspend() {
        Job job = job("old");

        SubflowBatch.pending("old", List.of("a"))
            .writeTo(job);

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(MetadataConstants.JOB_RESUME_ID, "new");

        job.setMetadata(jobMetadata);

        assertThat(SubflowBatch.fetch(job)).isEmpty();
    }

    @Test
    void testFetchIsEmptyWhenNoBatchWasStored() {
        assertThat(SubflowBatch.fetch(job("resume-1"))).isEmpty();
    }

    @Test
    void testWriteToAndFetchRoundTrip() {
        Job job = job("resume-1");

        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("a", "b"))
            .withChildJobId("a", 5L)
            .withDone("b", 6L, Job.Status.FAILED, "boom");

        subflowBatch.writeTo(job);

        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo("resume-1");
        assertThat(job.getMetadata(MetadataConstants.SUBFLOW_BATCH)).isInstanceOf(Map.class);
        assertThat(SubflowBatch.fetch(job)).contains(subflowBatch);
    }

    @Test
    void testRunningChildJobIdsListsPendingEntriesWithAChild() {
        SubflowBatch subflowBatch = SubflowBatch.pending("resume-1", List.of("a", "b", "c"))
            .withChildJobId("a", 5L)
            .withDone("b", 6L, Job.Status.COMPLETED, null);

        assertThat(subflowBatch.runningChildJobIds()).containsExactly(5L);
    }

    @Test
    void testFetchIsEmptyWhenAnEntryHasNoState() {
        assertThat(SubflowBatch.fetch(jobWithStoredEntry(Map.of("childJobId", 5L)))).isEmpty();
    }

    @Test
    void testFetchIsEmptyWhenAnEntryHasAnUnknownState() {
        assertThat(SubflowBatch.fetch(jobWithStoredEntry(Map.of("state", "RUNNING")))).isEmpty();
    }

    @Test
    void testFetchIsEmptyWhenAnEntryHasAnUnknownChildStatus() {
        assertThat(SubflowBatch.fetch(jobWithStoredEntry(Map.of("state", "DONE", "childStatus", "VANISHED"))))
            .isEmpty();
    }

    private static Job jobWithStoredEntry(Map<String, ?> storedEntry) {
        Job job = new Job();

        job.setId(7L);
        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1",
                MetadataConstants.SUBFLOW_BATCH, Map.of(
                    "jobResumeId", "resume-1",
                    "entries", Map.of("a", storedEntry))));

        return job;
    }

    private static Job job(String jobResumeId) {
        Job job = new Job();

        job.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, jobResumeId));

        return job;
    }
}
