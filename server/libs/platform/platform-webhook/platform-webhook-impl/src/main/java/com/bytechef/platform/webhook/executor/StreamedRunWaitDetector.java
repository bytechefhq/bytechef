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

package com.bytechef.platform.webhook.executor;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobSuspends;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tells whether a streamed run, with the workflows it called, can only go on after a person answers.
 *
 * @author Ivica Cardic
 */
final class StreamedRunWaitDetector {

    enum WaitState {
        ALSO_PEOPLE, NOBODY, ONLY_PEOPLE
    }

    private static final int JOBS_PER_QUERY = 200;
    private static final int MAX_OPEN_JOBS = 200;

    private final JobService jobService;
    private final TaskExecutionService taskExecutionService;

    StreamedRunWaitDetector(JobService jobService, TaskExecutionService taskExecutionService) {
        this.jobService = jobService;
        this.taskExecutionService = taskExecutionService;
    }

    WaitState getWaitState(long streamJobId) {
        OpenJobs openJobsResult = getOpenJobs(streamJobId);

        if (!openJobsResult.complete()) {
            return WaitState.ALSO_PEOPLE;
        }

        List<Job> openJobs = openJobsResult.jobs();

        if (openJobs.stream()
            .noneMatch(StreamedRunWaitDetector::hasOpenRequest)) {

            return WaitState.NOBODY;
        }

        return isWaitingOnlyForPeople(openJobs) ? WaitState.ONLY_PEOPLE : WaitState.ALSO_PEOPLE;
    }

    private boolean isWaitingOnlyForPeople(List<Job> openJobs) {
        if (openJobs.stream()
            .noneMatch(StreamedRunWaitDetector::isWaitingForPerson)) {

            return false;
        }

        Set<Long> openJobIds = openJobs.stream()
            .map(Job::getId)
            .collect(Collectors.toSet());
        Set<Long> callingTaskExecutionIds = openJobs.stream()
            .map(Job::getParentTaskExecutionId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        return openJobs.stream()
            .allMatch(job -> isPaused(job, openJobIds) && hasOnlyPausedTasks(job, callingTaskExecutionIds));
    }

    private OpenJobs getOpenJobs(long streamJobId) {
        Job streamJob = jobService.fetchJob(streamJobId)
            .orElse(null);

        if (streamJob == null || !isOpen(streamJob)) {
            return new OpenJobs(List.of(), true);
        }

        List<Job> openJobs = new ArrayList<>(List.of(streamJob));
        Deque<Job> remainingJobs = new ArrayDeque<>(openJobs);
        Set<Long> visitedJobIds = new HashSet<>(Set.of(streamJobId));

        while (!remainingJobs.isEmpty()) {
            List<Job> openCalledJobs = getOpenCalledJobs(remainingJobs.remove(), visitedJobIds);

            if (openJobs.size() + openCalledJobs.size() > MAX_OPEN_JOBS) {
                return new OpenJobs(openJobs, false);
            }

            openJobs.addAll(openCalledJobs);
            remainingJobs.addAll(openCalledJobs);
        }

        return new OpenJobs(openJobs, true);
    }

    private List<Job> getOpenCalledJobs(Job job, Set<Long> visitedJobIds) {
        List<Long> calledJobIds = Stream.concat(
            jobService.getChildJobIds(Objects.requireNonNull(job.getId()))
                .stream(),
            JobSuspends.fetchRunningSubflowJobIds(job)
                .stream())
            .filter(visitedJobIds::add)
            .toList();

        List<Job> openCalledJobs = new ArrayList<>();

        for (int index = 0; index < calledJobIds.size(); index += JOBS_PER_QUERY) {
            List<Long> queriedJobIds = calledJobIds.subList(
                index, Math.min(index + JOBS_PER_QUERY, calledJobIds.size()));

            jobService.getJobs(queriedJobIds)
                .stream()
                .filter(StreamedRunWaitDetector::isOpen)
                .forEach(openCalledJobs::add);
        }

        return openCalledJobs;
    }

    private static boolean isOpen(Job job) {
        Job.Status status = job.getStatus();

        return status == Job.Status.CREATED || status == Job.Status.STARTED || status == Job.Status.WAITING;
    }

    private static boolean hasOpenRequest(Job job) {
        if (job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends &&
            !queuedSuspends.isEmpty()) {

            return true;
        }

        return job.getMetadata(MetadataConstants.JOB_RESUME_ID) != null && !isAnswered(job) &&
            (JobSuspends.isSuspendedForApproval(job) || JobSuspends.isSuspendedForQuestion(job));
    }

    private static boolean isWaitingForPerson(Job job) {
        return !isAnswered(job) && (JobSuspends.isAwaitingApproval(job) || JobSuspends.isAwaitingQuestion(job));
    }

    private static boolean isAnswered(Job job) {
        return Objects.equals(
            job.getMetadata(MetadataConstants.JOB_RESUME_ID),
            job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
    }

    private static boolean isPaused(Job job, Set<Long> openJobIds) {
        if (job.getStatus() == Job.Status.STARTED) {
            return job.getMetadata(MetadataConstants.JOB_RESUME_ID) == null;
        }

        if (isWaitingForPerson(job)) {
            return true;
        }

        List<Long> subflowJobIds = JobSuspends.fetchRunningSubflowJobIds(job);

        return JobSuspends.isAwaitingSubflow(job) && !isAnswered(job) && !subflowJobIds.isEmpty() &&
            openJobIds.containsAll(subflowJobIds);
    }

    private boolean hasOnlyPausedTasks(Job job, Set<Long> callingTaskExecutionIds) {
        long jobId = Objects.requireNonNull(job.getId());

        List<TaskExecution> openTaskExecutions = taskExecutionService.getJobTaskExecutions(jobId)
            .stream()
            .filter(taskExecution -> isUnfinished(taskExecution) || isSuspended(taskExecution))
            .toList();

        Set<String> jobResumeIds = JobSuspends.getJobResumeIds(job);
        Set<Long> parentTaskExecutionIds = openTaskExecutions.stream()
            .map(TaskExecution::getParentId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        return !openTaskExecutions.isEmpty() && openTaskExecutions.stream()
            .allMatch(taskExecution -> {
                if (isSuspended(taskExecution)) {
                    return jobResumeIds.contains(getJobResumeId(taskExecution));
                }

                Long taskExecutionId = taskExecution.getId();

                return callingTaskExecutionIds.contains(taskExecutionId) ||
                    parentTaskExecutionIds.contains(taskExecutionId);
            });
    }

    private static boolean isUnfinished(TaskExecution taskExecution) {
        TaskExecution.Status status = taskExecution.getStatus();

        return !status.isTerminated();
    }

    private static boolean isSuspended(TaskExecution taskExecution) {
        return taskExecution.getStatus() == TaskExecution.Status.COMPLETED && JobSuspends.isSuspending(taskExecution);
    }

    private static String getJobResumeId(TaskExecution taskExecution) {
        return String.valueOf(taskExecution.getMetadata()
            .get(MetadataConstants.JOB_RESUME_ID));
    }

    private record OpenJobs(List<Job> jobs, boolean complete) {
    }
}
