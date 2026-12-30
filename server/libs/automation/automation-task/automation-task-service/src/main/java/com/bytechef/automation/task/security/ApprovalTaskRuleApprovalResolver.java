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

package com.bytechef.automation.task.security;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTaskDecisionRoute;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component("approvalTaskRuleApprovalResolver")
public class ApprovalTaskRuleApprovalResolver {

    private static final String ADMIN_ROLE = "ADMIN";
    private static final long NOBODY = -1;

    private final ApprovalTaskService approvalTaskService;
    private final ApprovalTokens approvalTokens;
    private final JobService jobService;
    private final PermissionService permissionService;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public ApprovalTaskRuleApprovalResolver(
        ApprovalTaskService approvalTaskService, ApprovalTokens approvalTokens, JobService jobService,
        PermissionService permissionService, TaskExecutionService taskExecutionService) {

        this.approvalTaskService = approvalTaskService;
        this.approvalTokens = approvalTokens;
        this.jobService = jobService;
        this.permissionService = permissionService;
        this.taskExecutionService = taskExecutionService;
    }

    public long getAssigneeId(long approvalTaskId) {
        List<ApprovalTask> approvalTasks = approvalTaskService.getApprovalTasks(List.of(approvalTaskId));

        return approvalTasks.stream()
            .map(ApprovalTask::getAssigneeId)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(NOBODY);
    }

    public ApprovalTaskDecisionRoute resolveDecisionRoute(long approvalTaskId, String login) {
        Optional<ApprovalSuspend> approvalSuspendOptional = fetchApprovalSuspend(approvalTaskId);

        if (approvalSuspendOptional.isEmpty()) {
            return ApprovalTaskDecisionRoute.FORM;
        }

        ApprovalSuspend approvalSuspend = approvalSuspendOptional.get();

        if (!approvalSuspend.paused()) {
            return ApprovalTaskDecisionRoute.NOT_PAUSED;
        }

        Optional<RuleApproval> ruleApprovalOptional = fetchRuleApproval(approvalSuspend);

        if (ruleApprovalOptional.isEmpty()) {
            return ApprovalTaskDecisionRoute.FORM;
        }

        RuleApproval ruleApproval = ruleApprovalOptional.get();

        return login.equalsIgnoreCase(ruleApproval.triggeredBy())
            ? ApprovalTaskDecisionRoute.RULE_SELF_STARTED : ApprovalTaskDecisionRoute.RULE;
    }

    public boolean isRuleWorkspaceAdmin(long approvalTaskId) {
        Optional<ApprovalSuspend> approvalSuspendOptional = fetchApprovalSuspend(approvalTaskId);

        if (approvalSuspendOptional.isEmpty()) {
            return false;
        }

        Optional<RuleApproval> ruleApprovalOptional = fetchRuleApproval(approvalSuspendOptional.get());

        if (ruleApprovalOptional.isEmpty()) {
            return false;
        }

        RuleApproval ruleApproval = ruleApprovalOptional.get();

        Long workspaceId = ruleApproval.workspaceId();

        return workspaceId != null && permissionService.hasWorkspaceRole(workspaceId, ADMIN_ROLE);
    }

    private Optional<ApprovalSuspend> fetchApprovalSuspend(long approvalTaskId) {
        ApprovalTask approvalTask = approvalTaskService.getApprovalTask(approvalTaskId);

        String jobResumeIdString = approvalTask.getJobResumeId();

        if (jobResumeIdString == null) {
            return Optional.empty();
        }

        Optional<JobResumeId> jobResumeIdOptional = approvalTokens.resolveJobResumeId(jobResumeIdString);

        if (jobResumeIdOptional.isEmpty()) {
            return Optional.empty();
        }

        JobResumeId jobResumeId = jobResumeIdOptional.get();

        Job job = jobService.getJob(jobResumeId.getJobId());

        if (jobResumeId.matches((String) job.getMetadata(MetadataConstants.JOB_RESUME_ID))) {
            return Optional.of(
                new ApprovalSuspend(
                    true, MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID)));
        }

        Optional<Map<?, ?>> queuedSuspendOptional = JobSuspends.fetchQueuedSuspend(job, jobResumeId);

        if (queuedSuspendOptional.isPresent()) {
            Map<?, ?> queuedSuspend = queuedSuspendOptional.get();

            Number taskExecutionId = (Number) queuedSuspend.get(MetadataConstants.TASK_EXECUTION_RESUME_ID);

            return Optional.of(new ApprovalSuspend(false, taskExecutionId.longValue()));
        }

        Job.Status status = job.getStatus();

        return status == Job.Status.CREATED || status == Job.Status.STARTED
            ? Optional.of(new ApprovalSuspend(false, null)) : Optional.empty();
    }

    private Optional<RuleApproval> fetchRuleApproval(ApprovalSuspend approvalSuspend) {
        Long taskExecutionId = approvalSuspend.taskExecutionId();

        if (taskExecutionId == null) {
            return Optional.empty();
        }

        TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        Map<?, ?> continueParameters = SuspendUtils.extractContinueParameters(taskExecution.getMetadata());

        if (continueParameters == null || !continueParameters.containsKey(ToolSuspendConstants.RULE_IDS)) {
            return Optional.empty();
        }

        Object triggeredBy = continueParameters.get(ToolSuspendConstants.RULE_TRIGGERED_BY);
        Object workspaceId = continueParameters.get(ToolSuspendConstants.RULE_WORKSPACE_ID);

        return Optional.of(
            new RuleApproval(
                triggeredBy == null ? null : triggeredBy.toString(),
                workspaceId == null ? null : Long.valueOf(workspaceId.toString())));
    }

    private record ApprovalSuspend(boolean paused, @Nullable Long taskExecutionId) {
    }

    private record RuleApproval(@Nullable String triggeredBy, @Nullable Long workspaceId) {
    }
}
