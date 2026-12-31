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

package com.bytechef.automation.task.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.task.audit.ApprovalTaskAuditEvents;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTaskDecisionRoute;
import com.bytechef.automation.task.domain.ApprovalTaskStatusException;
import com.bytechef.automation.task.domain.PendingApproval;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.security.ApprovalTaskRuleApprovalResolver;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PostFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ApprovalTaskFacadeImpl implements ApprovalTaskFacade {

    private static final String APPROVED = "approved";
    private static final String COMMENT = "comment";
    private static final String NOT_PAUSED_MESSAGE =
        "The run has not paused for this approval yet. Try again shortly.";

    private static final Logger log = LoggerFactory.getLogger(ApprovalTaskFacadeImpl.class);

    private final ApprovalTaskRuleApprovalResolver approvalTaskRuleApprovalResolver;
    private final ApprovalTaskService approvalTaskService;
    private final ApprovalTokens approvalTokens;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;
    private final PermissionService permissionService;
    private final PrincipalJobService principalJobService;
    private final ProjectDeploymentService projectDeploymentService;
    private final @Nullable String publicUrl;
    private final TaskExecutionService taskExecutionService;
    private final UserService userService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ApprovalTaskFacadeImpl(
        ApprovalTaskRuleApprovalResolver approvalTaskRuleApprovalResolver, ApprovalTaskService approvalTaskService,
        ApprovalTokens approvalTokens, JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        JobResumeFacade jobResumeFacade, JobService jobService, PermissionService permissionService,
        PrincipalJobService principalJobService, ProjectDeploymentService projectDeploymentService,
        @Value("${bytechef.public-url:#{null}}") @Nullable String publicUrl,
        TaskExecutionService taskExecutionService, UserService userService, WorkflowService workflowService) {

        this.approvalTaskRuleApprovalResolver = approvalTaskRuleApprovalResolver;
        this.approvalTaskService = approvalTaskService;
        this.approvalTokens = approvalTokens;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
        this.permissionService = permissionService;
        this.principalJobService = principalJobService;
        this.projectDeploymentService = projectDeploymentService;
        this.publicUrl = publicUrl;
        this.taskExecutionService = taskExecutionService;
        this.userService = userService;
        this.workflowService = workflowService;
    }

    @Override
    @PreAuthorize("isTenantAdmin() or " +
        "hasPermission(@approvalTaskJobResolver.getJobId(#approvalTask.jobResumeId), 'Job', 'DEPLOYMENT_EDIT')")
    public ApprovalTask createApprovalTask(ApprovalTask approvalTask) {
        JobResumeId jobResumeId = resolveJobResumeId(approvalTask);

        approvalTask.setEnvironment(getEnvironment(jobResumeId.getJobId()));
        approvalTask.setJobId(jobResumeId.getJobId());

        return approvalTaskService.create(approvalTask);
    }

    @Override
    @Audited(event = ApprovalTaskAuditEvents.APPROVAL_TASK_CREATED, data = {
        @AuditData(key = "approvalTaskId", value = "#result?.id"),
        @AuditData(key = "name", value = "#approvalTask.name")
    })
    @PreAuthorize("isTenantAdmin()")
    public ApprovalTask createManualApprovalTask(ApprovalTask approvalTask) {
        return approvalTaskService.create(approvalTask);
    }

    @Override
    @PreAuthorize("isTenantAdmin() or " +
        "hasPermission(@approvalTaskJobResolver.getJobId(#approvalTask.jobResumeId), 'Job', 'DEPLOYMENT_EDIT')")
    public RespondentApprovalTasks createRespondentApprovalTasks(
        ApprovalTask approvalTask, List<String> emails, boolean onlyForOthers) {

        JobResumeId jobResumeId = resolveJobResumeId(approvalTask);

        long jobId = jobResumeId.getJobId();

        if (onlyForOthers && isStartedByOneOf(jobService.getJob(jobId), emails)) {
            return RespondentApprovalTasks.NOT_NEEDED;
        }

        Set<Long> userIds = getActivatedUserIds(jobId, emails);

        if (userIds.isEmpty()) {
            return RespondentApprovalTasks.NO_ACCOUNT;
        }

        Optional<Long> projectDeploymentIdOptional = principalJobService.fetchJobPrincipalId(
            jobId, PlatformType.AUTOMATION);

        if (projectDeploymentIdOptional.isEmpty()) {
            return RespondentApprovalTasks.NOT_SUPPORTED;
        }

        Environment environment = getEnvironment(jobId);
        Set<Long> askedUserIds = getAskedUserIds(jobResumeId, userIds);

        for (Long userId : userIds) {
            if (askedUserIds.contains(userId)) {
                continue;
            }

            approvalTaskService.create(
                ApprovalTask.builder()
                    .name(approvalTask.getName())
                    .description(approvalTask.getDescription())
                    .jobId(jobId)
                    .jobResumeId(approvalTask.getJobResumeId())
                    .environment(environment)
                    .status(approvalTask.getStatus())
                    .priority(approvalTask.getPriority())
                    .assigneeId(userId)
                    .dueDate(approvalTask.getDueDate())
                    .build());
        }

        return RespondentApprovalTasks.CREATED;
    }

    @Override
    @Transactional(readOnly = true)
    public RespondentApprovalTasks fetchRespondentApprovalTasks(String jobResumeId, List<String> emails) {
        Optional<JobResumeId> jobResumeIdOptional = approvalTokens.resolveJobResumeId(jobResumeId);

        if (jobResumeIdOptional.isEmpty()) {
            return RespondentApprovalTasks.NOT_NEEDED;
        }

        JobResumeId resolvedJobResumeId = jobResumeIdOptional.get();

        long jobId = resolvedJobResumeId.getJobId();

        Job job = jobService.getJob(jobId);

        if (!isStartedByAKnownPerson(job) || isStartedByOneOf(job, emails)) {
            return RespondentApprovalTasks.NOT_NEEDED;
        }

        Set<Long> userIds = getActivatedUserIds(jobId, emails);

        if (userIds.isEmpty()) {
            return RespondentApprovalTasks.NO_ACCOUNT;
        }

        Set<Long> askedUserIds = getAskedUserIds(resolvedJobResumeId, userIds);

        return askedUserIds.isEmpty() ? RespondentApprovalTasks.NOT_SUPPORTED : RespondentApprovalTasks.CREATED;
    }

    @Override
    @Audited(event = ApprovalTaskAuditEvents.APPROVAL_TASK_DECIDED, data = {
        @AuditData(key = "approvalTaskId", value = "#id"),
        @AuditData(key = "approved", value = "#approved")
    })
    @PreAuthorize("isTenantAdmin() or @approvalTaskRuleApprovalResolver.isRuleWorkspaceAdmin(#id)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ApprovalTask decideApprovalTask(long id, boolean approved, @Nullable String comment) {
        ApprovalTask approvalTask = approvalTaskService.getApprovalTask(id);

        String jobResumeId = approvalTask.getJobResumeId();

        if (jobResumeId == null) {
            throw new ApprovalTaskStatusException("No run waits on this task, so there is nothing to decide.");
        }

        String currentUserLogin = SecurityUtils.getCurrentUserLogin();

        ApprovalTaskDecisionRoute approvalTaskDecisionRoute = approvalTaskRuleApprovalResolver.resolveDecisionRoute(
            id, currentUserLogin);

        if (approvalTaskDecisionRoute == ApprovalTaskDecisionRoute.NOT_PAUSED) {
            throw new ApprovalTaskStatusException(NOT_PAUSED_MESSAGE);
        }

        if (approved && approvalTaskDecisionRoute == ApprovalTaskDecisionRoute.RULE_SELF_STARTED) {
            throw new ApprovalTaskStatusException(
                "You started this run, so someone else has to approve this request. You can still discard it.");
        }

        Map<String, Object> data = new HashMap<>();

        data.put(APPROVED, approved);

        if (comment != null && !comment.isBlank()) {
            data.put(COMMENT, comment);
        }

        JobResumeOutcome jobResumeOutcome;

        try {
            jobResumeOutcome = jobResumeFacade.resumeJob(
                jobResumeId, data, Responder.byteChef(getAccountEmail(currentUserLogin), currentUserLogin));
        } catch (ApprovalInputException approvalInputException) {
            throw new ApprovalTaskStatusException(approvalInputException.getMessage());
        }

        if (jobResumeOutcome != JobResumeOutcome.OK) {
            log.warn("Approval task {} could not be decided: {}", id, jobResumeOutcome);

            throw new ApprovalTaskStatusException(
                switch (jobResumeOutcome) {
                    case NOT_YET_SUSPENDED -> NOT_PAUSED_MESSAGE;
                    case JOB_FAILED -> "The run failed, so this approval can no longer be decided.";
                    case NOT_ALLOWED -> JobResumeFacade.NOT_ALLOWED_TEXT;
                    case INVALID_ID -> "The run no longer waits on this approval.";
                    default -> "This approval can no longer be decided: it was already decided, expired or cancelled.";
                });
        }

        return approvalTaskService.getApprovalTask(id);
    }

    @Override
    @Audited(event = ApprovalTaskAuditEvents.APPROVAL_TASK_DELETED, data = {
        @AuditData(key = "approvalTaskId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'ApprovalTask', 'DEPLOYMENT_EDIT')")
    public void deleteApprovalTask(long id) {
        approvalTaskService.delete(id);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'ApprovalTask', 'DEPLOYMENT_VIEW') or " +
        "isCurrentUser(@approvalTaskRuleApprovalResolver.getAssigneeId(#id))")
    @Transactional(readOnly = true)
    public ApprovalTask getApprovalTask(long id) {
        return approvalTaskService.getApprovalTask(id);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'ApprovalTask', 'DEPLOYMENT_VIEW') or " +
        "isCurrentUser(@approvalTaskRuleApprovalResolver.getAssigneeId(#id))")
    @Transactional(readOnly = true)
    public ApprovalTaskDecisionRoute getApprovalTaskDecisionRoute(long id) {
        return approvalTaskRuleApprovalResolver.resolveDecisionRoute(id, SecurityUtils.getCurrentUserLogin());
    }

    @Override
    @PostFilter("isTenantAdmin() or (filterObject.assigneeId != null and isCurrentUser(filterObject.assigneeId))")
    @Transactional(readOnly = true)
    public List<ApprovalTask> getApprovalTasks(@Nullable Integer environmentId) {
        if (permissionService.isTenantAdmin()) {
            return new ArrayList<>(approvalTaskService.getApprovalTasks(environmentId));
        }

        return userService.fetchCurrentUser()
            .map(user -> approvalTaskService.getAssignedApprovalTasks(user.getId(), environmentId))
            .map(ArrayList::new)
            .orElseGet(ArrayList::new);
    }

    @Override
    @PostFilter("hasPermission(filterObject.id, 'ApprovalTask', 'DEPLOYMENT_VIEW') or " +
        "isResourceOwner(filterObject.id, 'ApprovalTask')")
    @Transactional(readOnly = true)
    public List<ApprovalTask> getApprovalTasks(List<Long> ids) {
        return approvalTaskService.getApprovalTasks(ids);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<PendingApproval> getPendingApprovals(@Nullable Integer environmentId) {
        List<PendingApproval> pendingApprovals = new ArrayList<>();

        for (Job job : jobService.getStaleJobs(Job.Status.WAITING, Instant.now())) {
            Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);
            Long jobId = job.getId();

            if (jobResumeId == null || jobId == null || !JobSuspends.isAwaitingApproval(job)) {
                continue;
            }

            if (environmentId != null) {
                Environment environment;

                try {
                    environment = getEnvironment(jobId);
                } catch (RuntimeException runtimeException) {
                    log.warn("Could not resolve the environment of suspended job {}", jobId, runtimeException);

                    continue;
                }

                if (environment.ordinal() != environmentId) {
                    continue;
                }
            }

            Instant expiresAt = resolveExpiresAt(job);

            String formUrl = ApprovalFormUrls.buildFormUrl(
                publicUrl, jobResumeId.toString(), approvalTokens, expiresAt)
                .orElse(null);

            pendingApprovals.add(
                new PendingApproval(jobId, resolveWorkflowLabel(job), formUrl, job.getCreatedDate(), expiresAt));
        }

        pendingApprovals.sort(
            Comparator.comparing(
                PendingApproval::createdDate, Comparator.nullsLast(Comparator.reverseOrder())));

        return pendingApprovals;
    }

    @Override
    @Audited(event = ApprovalTaskAuditEvents.APPROVAL_TASK_UPDATED, data = {
        @AuditData(key = "approvalTaskId", value = "#approvalTask.id"),
        @AuditData(key = "name", value = "#approvalTask.name"),
        @AuditData(key = "status", value = "#approvalTask.status")
    })
    @PreAuthorize("hasPermission(#approvalTask.id, 'ApprovalTask', 'DEPLOYMENT_EDIT')")
    public ApprovalTask updateApprovalTask(ApprovalTask approvalTask) {
        return approvalTaskService.update(approvalTask);
    }

    private JobResumeId resolveJobResumeId(ApprovalTask approvalTask) {
        String jobResumeIdString = approvalTask.getJobResumeId();

        Assert.notNull(jobResumeIdString, "'jobResumeId' must not be null");

        JobResumeId jobResumeId = approvalTokens.resolveJobResumeId(jobResumeIdString)
            .orElse(null);

        if (jobResumeId == null) {
            log.warn("Rejected approval task '{}': its resume token is invalid or expired", approvalTask.getName());

            throw new IllegalArgumentException("Invalid or expired approval token");
        }

        return jobResumeId;
    }

    private static boolean isStartedByAKnownPerson(Job job) {
        return job.getMetadata(MetadataConstants.RESTARTED_BY) == null &&
            job.getMetadata(MetadataConstants.STARTED_BY) instanceof String;
    }

    private boolean isStartedByOneOf(Job job, List<String> emails) {
        if (!isStartedByAKnownPerson(job)) {
            return false;
        }

        String accountEmail = getAccountEmail((String) job.getMetadata(MetadataConstants.STARTED_BY));

        return emails.stream()
            .anyMatch(accountEmail::equalsIgnoreCase);
    }

    private Set<Long> getActivatedUserIds(long jobId, List<String> emails) {
        Set<Long> userIds = new LinkedHashSet<>();
        int missingAccountCount = 0;

        for (String email : emails) {
            Optional<Long> userIdOptional = userService.fetchUserByEmail(email)
                .filter(User::isActivated)
                .map(User::getId);

            if (userIdOptional.isPresent()) {
                userIds.add(userIdOptional.get());
            } else {
                missingAccountCount++;
            }
        }

        if (missingAccountCount > 0) {
            log.warn(
                "{} of {} people who can answer a request of run {} have no active account and get no task",
                missingAccountCount, emails.size(), jobId);
        }

        return userIds;
    }

    private Set<Long> getAskedUserIds(JobResumeId jobResumeId, Set<Long> userIds) {
        Set<Long> askedUserIds = new HashSet<>();

        for (ApprovalTask approvalTask : approvalTaskService.getUnresolvedApprovalTasks(jobResumeId.getJobId())) {
            Long assigneeId = approvalTask.getAssigneeId();
            String jobResumeIdString = approvalTask.getJobResumeId();

            if (assigneeId == null || jobResumeIdString == null || !userIds.contains(assigneeId)) {
                continue;
            }

            Optional<JobResumeId> jobResumeIdOptional = approvalTokens.resolveJobResumeId(jobResumeIdString);

            if (jobResumeIdOptional.isPresent() && jobResumeId.equals(jobResumeIdOptional.get())) {
                askedUserIds.add(assigneeId);
            }
        }

        return askedUserIds;
    }

    private String getAccountEmail(String login) {
        try {
            return userService.fetchUserByLogin(login)
                .filter(User::isActivated)
                .map(User::getEmail)
                .orElse("");
        } catch (UnsupportedOperationException exception) {
            log.warn("Cannot resolve the email of the signed-in account, fetchUserByLogin is not supported", exception);

            return "";
        }
    }

    private String resolveWorkflowLabel(Job job) {
        try {
            Workflow workflow = workflowService.getWorkflow(job.getWorkflowId());

            String label = workflow.getLabel();

            return label == null || label.isBlank() ? job.getWorkflowId() : label;
        } catch (Exception exception) {
            return job.getWorkflowId();
        }
    }

    private @Nullable Instant resolveExpiresAt(Job job) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return null;
        }

        try {
            TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionResumeId);

            return SuspendUtils.extractSuspendExpiresAt(taskExecution.getMetadata());
        } catch (Exception exception) {
            return null;
        }
    }

    private Environment getEnvironment(long jobId) {
        Optional<Long> projectDeploymentIdOptional = principalJobService.fetchJobPrincipalId(
            jobId, PlatformType.AUTOMATION);

        if (projectDeploymentIdOptional.isPresent()) {
            ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(
                projectDeploymentIdOptional.get());

            return projectDeployment.getEnvironment();
        }

        Optional<Long> integrationInstanceIdOptional = principalJobService.fetchJobPrincipalId(
            jobId, PlatformType.EMBEDDED);

        if (integrationInstanceIdOptional.isEmpty()) {
            return Environment.DEVELOPMENT;
        }

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            PlatformType.EMBEDDED);

        Environment[] environments = Environment.values();

        return environments[(int) jobPrincipalAccessor.getEnvironmentId(integrationInstanceIdOptional.get())];
    }
}
