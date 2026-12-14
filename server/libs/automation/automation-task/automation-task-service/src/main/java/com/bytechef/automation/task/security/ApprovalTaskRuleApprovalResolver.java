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
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component("approvalTaskRuleApprovalResolver")
public class ApprovalTaskRuleApprovalResolver {

    private static final String ADMIN_ROLE = "ADMIN";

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

    public Optional<RuleApproval> fetchRuleApproval(long approvalTaskId) {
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

        String currentJobResumeId = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (!jobResumeId.matches(currentJobResumeId)) {
            return Optional.empty();
        }

        Long taskExecutionId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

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

    public boolean isRuleWorkspaceAdmin(long approvalTaskId) {
        Optional<RuleApproval> ruleApprovalOptional = fetchRuleApproval(approvalTaskId);

        if (ruleApprovalOptional.isEmpty()) {
            return false;
        }

        RuleApproval ruleApproval = ruleApprovalOptional.get();

        Long workspaceId = ruleApproval.workspaceId();

        return workspaceId != null && permissionService.hasWorkspaceRole(workspaceId, ADMIN_ROLE);
    }

    public record RuleApproval(@Nullable String triggeredBy, @Nullable Long workspaceId) {
    }
}
