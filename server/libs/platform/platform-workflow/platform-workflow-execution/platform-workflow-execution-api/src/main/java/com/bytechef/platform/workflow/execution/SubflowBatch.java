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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The sub-workflows an agent job's current suspend waits on, one entry per tool call request of the model round, keyed
 * by request id. It is stored in the job's metadata as plain maps, so the job JSON stays readable without this class:
 * {@code {jobResumeId, entries: {requestId: {state, childJobId, childStatus, error}}}}.
 *
 * @author Ivica Cardic
 */
public record SubflowBatch(String jobResumeId, Map<String, Entry> entries) {

    private static final String CHILD_JOB_ID = "childJobId";
    private static final String CHILD_STATUS = "childStatus";
    private static final String ENTRIES = "entries";
    private static final String ERROR = "error";
    private static final String JOB_RESUME_ID = "jobResumeId";
    private static final String STATE = "state";

    private static final Logger log = LoggerFactory.getLogger(SubflowBatch.class);

    public SubflowBatch {
        Objects.requireNonNull(jobResumeId, "jobResumeId");
        Objects.requireNonNull(entries, "entries");

        for (Map.Entry<String, Entry> entry : entries.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "requestId");
            Objects.requireNonNull(entry.getValue(), "entry");
        }

        entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    public enum State {
        PENDING, DONE
    }

    /**
     * One request of the batch. A pending entry has no outcome yet, so it has neither a child status nor an error; a
     * done entry has an outcome: an error, or the child job it ran as with the status that child ended with.
     */
    public record Entry(State state, @Nullable Long childJobId, Job.@Nullable Status childStatus,
        @Nullable String error) {

        public Entry {
            Objects.requireNonNull(state, "state");

            if (state == State.PENDING) {
                Validate.isTrue(
                    childStatus == null && error == null, "A pending entry has no outcome, got status %s and error %s",
                    childStatus, error);
            } else {
                Validate.isTrue(
                    error != null || (childJobId != null && childStatus != null),
                    "A done entry has an error or a child job id and status, got child job %s and status %s",
                    childJobId, childStatus);
            }
        }
    }

    /**
     * A batch with every request pending.
     *
     * @throws IllegalArgumentException when there are no request ids or one is repeated
     */
    public static SubflowBatch pending(String jobResumeId, List<String> requestIds) {
        Validate.notEmpty(requestIds, "A sub-workflow batch has at least one request");

        Map<String, Entry> entries = new LinkedHashMap<>();

        for (String requestId : requestIds) {
            Validate.isTrue(
                entries.put(Objects.requireNonNull(requestId, "requestId"),
                    new Entry(State.PENDING, null, null, null)) == null,
                "The request id %s is repeated", requestId);
        }

        return new SubflowBatch(jobResumeId, entries);
    }

    /**
     * The batch stored for the job's current suspend; empty when none was stored, it belongs to an earlier suspend, or
     * it is malformed.
     */
    public static Optional<SubflowBatch> fetch(Job job) {
        if (!(job.getMetadata(MetadataConstants.SUBFLOW_BATCH) instanceof Map<?, ?> stored)) {
            return Optional.empty();
        }

        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (jobResumeId == null || !Objects.equals(jobResumeId, stored.get(JOB_RESUME_ID)) ||
            !(stored.get(ENTRIES) instanceof Map<?, ?> storedEntries)) {

            return Optional.empty();
        }

        Map<String, Entry> entries = new LinkedHashMap<>();

        for (Map.Entry<?, ?> storedEntry : storedEntries.entrySet()) {
            if (!(storedEntry.getValue() instanceof Map<?, ?> entry)) {
                return Optional.empty();
            }

            Entry batchEntry = toEntry(entry);

            if (batchEntry == null) {
                log.error(
                    "The sub-workflow batch of job {} (resume id {}) has a malformed entry for request {}: {}; it is " +
                        "ignored",
                    job.getId(), jobResumeId, storedEntry.getKey(), entry);

                return Optional.empty();
            }

            entries.put(String.valueOf(storedEntry.getKey()), batchEntry);
        }

        return Optional.of(new SubflowBatch(jobResumeId.toString(), entries));
    }

    /**
     * The child job ids stored in the job's batch for its current suspend, read leniently: the numeric child job id of
     * every entry, whatever its state, even when {@link #fetch} rejects the batch as malformed. Empty when no batch of
     * the current suspend is stored. Use it only to stop the children of an agent that is failing.
     */
    public static List<Long> fetchRecordedChildJobIds(Job job) {
        if (!(job.getMetadata(MetadataConstants.SUBFLOW_BATCH) instanceof Map<?, ?> stored)) {
            return List.of();
        }

        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (jobResumeId == null || !Objects.equals(jobResumeId, stored.get(JOB_RESUME_ID)) ||
            !(stored.get(ENTRIES) instanceof Map<?, ?> storedEntries)) {

            return List.of();
        }

        List<Long> childJobIds = new ArrayList<>();

        for (Object storedEntry : storedEntries.values()) {
            if (storedEntry instanceof Map<?, ?> entry && entry.get(CHILD_JOB_ID) instanceof Number number) {
                childJobIds.add(number.longValue());
            }
        }

        return childJobIds;
    }

    public void writeTo(Job job) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(MetadataConstants.SUBFLOW_BATCH, toMap());

        job.setMetadata(jobMetadata);
    }

    /**
     * Records the child job a pending request runs as. A done or unknown request is left as it is.
     *
     * @throws IllegalStateException when the request already runs as a different child job, since one request never
     *                               runs twice
     */
    public SubflowBatch withChildJobId(String requestId, long childJobId) {
        Entry entry = entries.get(requestId);

        if (entry == null || entry.state() == State.DONE) {
            return this;
        }

        Long existingChildJobId = entry.childJobId();

        if (existingChildJobId != null) {
            if (existingChildJobId != childJobId) {
                throw new IllegalStateException(
                    "Request %s of batch %s already runs as child job %d, not %d".formatted(
                        requestId, jobResumeId, existingChildJobId, childJobId));
            }

            return this;
        }

        return with(requestId, new Entry(State.PENDING, childJobId, null, null));
    }

    /**
     * Marks a pending request done with its outcome. A done or unknown request is left as it is. When no child job id
     * is given (a launch error), the child job id already recorded is kept, so the cancel and the failure listener can
     * still reach a child that started.
     */
    public SubflowBatch withDone(
        String requestId, @Nullable Long childJobId, Job.@Nullable Status childStatus, @Nullable String error) {

        Entry entry = entries.get(requestId);

        if (entry == null || entry.state() == State.DONE) {
            return this;
        }

        return with(
            requestId,
            new Entry(State.DONE, childJobId == null ? entry.childJobId() : childJobId, childStatus, error));
    }

    public boolean isComplete() {
        return entries.values()
            .stream()
            .allMatch(entry -> entry.state() == State.DONE);
    }

    /**
     * The child jobs of the entries that are still pending.
     */
    public List<Long> runningChildJobIds() {
        return entries.values()
            .stream()
            .filter(entry -> entry.state() == State.PENDING && entry.childJobId() != null)
            .map(Entry::childJobId)
            .toList();
    }

    private SubflowBatch with(String requestId, Entry entry) {
        Map<String, Entry> updatedEntries = new LinkedHashMap<>(entries);

        updatedEntries.put(requestId, entry);

        return new SubflowBatch(jobResumeId, updatedEntries);
    }

    private Map<String, Object> toMap() {
        Map<String, Object> storedEntries = new LinkedHashMap<>();

        for (Map.Entry<String, Entry> batchEntry : entries.entrySet()) {
            Entry entry = batchEntry.getValue();
            Job.Status childStatus = entry.childStatus();
            Map<String, Object> storedEntry = new HashMap<>();

            storedEntry.put(STATE, entry.state()
                .name());
            storedEntry.put(CHILD_JOB_ID, entry.childJobId());
            storedEntry.put(CHILD_STATUS, childStatus == null ? null : childStatus.name());
            storedEntry.put(ERROR, entry.error());

            storedEntries.put(batchEntry.getKey(), storedEntry);
        }

        Map<String, Object> stored = new HashMap<>();

        stored.put(JOB_RESUME_ID, jobResumeId);
        stored.put(ENTRIES, storedEntries);

        return stored;
    }

    private static @Nullable Entry toEntry(Map<?, ?> entry) {
        State state = toEnum(State.class, entry.get(STATE));

        if (state == null) {
            return null;
        }

        Object childStatus = entry.get(CHILD_STATUS);
        Job.Status jobStatus = null;

        if (childStatus != null) {
            jobStatus = toEnum(Job.Status.class, childStatus);

            if (jobStatus == null) {
                return null;
            }
        }

        Object childJobId = entry.get(CHILD_JOB_ID);
        Object error = entry.get(ERROR);

        try {
            return new Entry(
                state, childJobId instanceof Number number ? number.longValue() : null, jobStatus,
                error == null ? null : error.toString());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static <E extends Enum<E>> @Nullable E toEnum(Class<E> enumClass, @Nullable Object value) {
        if (value == null) {
            return null;
        }

        try {
            return Enum.valueOf(enumClass, value.toString());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
