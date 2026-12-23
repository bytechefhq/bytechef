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

package com.bytechef.platform.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException.Reason;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.facade.ResponderAccessResolver.ResponderAccess;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Service
public class ApprovalFormFacadeImpl implements ApprovalFormFacade {

    private static final String ENVIRONMENT_ID_METADATA_KEY = "environmentId";
    private static final String RESPONDENTS_RESTRICTED = "respondentsRestricted";

    private final ObjectProvider<ApprovalTokens> approvalTokensProvider;
    private final JobService jobService;
    private final ResponderAccessResolver responderAccessResolver;
    private final TaskExecutionService taskExecutionService;
    private final TaskStateFacade taskStateFacade;
    private final TransactionOperations transactionOperations;
    private final ObjectProvider<UserService> userServiceProvider;

    @Autowired
    @SuppressFBWarnings("EI")
    public ApprovalFormFacadeImpl(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, JobService jobService,
        TaskExecutionService taskExecutionService, TaskStateFacade taskStateFacade,
        PlatformTransactionManager platformTransactionManager, ObjectProvider<UserService> userServiceProvider) {

        this(
            approvalTokensProvider, jobService, taskExecutionService, taskStateFacade,
            createReadOnlyTransactionTemplate(platformTransactionManager), userServiceProvider);
    }

    @SuppressFBWarnings("EI")
    public ApprovalFormFacadeImpl(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, JobService jobService,
        TaskExecutionService taskExecutionService, TaskStateFacade taskStateFacade,
        TransactionOperations transactionOperations, ObjectProvider<UserService> userServiceProvider) {

        this.approvalTokensProvider = approvalTokensProvider;
        this.jobService = jobService;
        this.responderAccessResolver = new ResponderAccessResolver(taskStateFacade);
        this.taskExecutionService = taskExecutionService;
        this.taskStateFacade = taskStateFacade;
        this.transactionOperations = transactionOperations;
        this.userServiceProvider = userServiceProvider;
    }

    @Override
    public Optional<String> fetchAccountEmail(String login) {
        UserService userService = userServiceProvider.getIfAvailable();

        if (userService == null) {
            return Optional.empty();
        }

        return userService.fetchUserByLogin(login)
            .filter(User::isActivated)
            .map(User::getEmail);
    }

    @Override
    public Optional<Map<String, ?>> fetchApprovalForm(String id, @Nullable String accountEmail) {
        String innerToken = resolveInnerToken(id)
            .orElseThrow(() -> new IllegalArgumentException("Invalid approval form id"));

        JobResumeId jobResumeId = JobResumeId.parse(innerToken);

        Responder responder = accountEmail == null || !isCurrentTenant(jobResumeId)
            ? null : Responder.byteChef(accountEmail, null);

        FormResult formResult = TenantContext.callWithTenantId(
            jobResumeId.getTenantId(),
            () -> Objects.requireNonNull(
                transactionOperations.execute(transactionStatus -> fetchApprovalForm(jobResumeId, responder))));

        if (formResult.refused()) {
            throw new ApprovalFormAccessException(accountEmail == null ? Reason.UNAUTHORIZED : Reason.FORBIDDEN);
        }

        return Optional.ofNullable(formResult.approvalForm());
    }

    @Override
    public boolean isNotYetPaused(String id, @Nullable String accountEmail) {
        Optional<String> innerTokenOptional = resolveInnerToken(id);

        if (innerTokenOptional.isEmpty()) {
            return false;
        }

        JobResumeId jobResumeId;

        try {
            jobResumeId = JobResumeId.parse(innerTokenOptional.get());
        } catch (IllegalArgumentException illegalArgumentException) {
            return false;
        }

        Responder responder = accountEmail == null || !isCurrentTenant(jobResumeId)
            ? null : Responder.byteChef(accountEmail, null);

        Optional<ResponderAccess> responderAccessOptional = TenantContext.callWithTenantId(
            jobResumeId.getTenantId(),
            () -> Objects.requireNonNull(
                transactionOperations.execute(
                    transactionStatus -> fetchNotYetPausedAccess(jobResumeId, responder))));

        if (responderAccessOptional.isEmpty()) {
            return false;
        }

        ResponderAccess responderAccess = responderAccessOptional.get();

        if (responderAccess == ResponderAccess.REFUSED || responderAccess == ResponderAccess.UNREADABLE) {
            throw new ApprovalFormAccessException(accountEmail == null ? Reason.UNAUTHORIZED : Reason.FORBIDDEN);
        }

        return true;
    }

    private Optional<ResponderAccess> fetchNotYetPausedAccess(
        JobResumeId jobResumeId, @Nullable Responder responder) {

        Optional<Job> jobOptional = jobService.fetchJob(jobResumeId.getJobId());

        if (jobOptional.isEmpty()) {
            return Optional.empty();
        }

        Job job = jobOptional.get();

        if (jobResumeId.matches((String) job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {
            return Optional.empty();
        }

        Job.Status status = job.getStatus();

        if (status == Job.Status.CREATED || status == Job.Status.STARTED) {
            return Optional.of(ResponderAccess.UNRESTRICTED);
        }

        if (status != Job.Status.STOPPED) {
            return Optional.empty();
        }

        if (jobResumeId.matches((String) job.getMetadata(MetadataConstants.JOB_RESUME_ID))) {
            return Optional.of(ResponderAccess.UNRESTRICTED);
        }

        Optional<Map<?, ?>> queuedSuspendOptional = JobSuspends.fetchQueuedSuspend(job, jobResumeId);

        if (queuedSuspendOptional.isEmpty()) {
            return Optional.empty();
        }

        Map<?, ?> queuedSuspend = queuedSuspendOptional.get();

        @Nullable
        TaskExecution taskExecution =
            queuedSuspend.get(MetadataConstants.TASK_EXECUTION_RESUME_ID) instanceof Number taskExecutionId
                ? taskExecutionService.fetchTaskExecution(taskExecutionId.longValue())
                    .orElse(null)
                : null;

        Map<String, ?> taskExecutionMetadata = taskExecution == null ? Map.of() : taskExecution.getMetadata();

        return Optional.of(
            responderAccessResolver.resolve(job, jobResumeId, taskExecution, taskExecutionMetadata, responder));
    }

    private FormResult fetchApprovalForm(JobResumeId jobResumeId, @Nullable Responder responder) {
        Optional<Job> jobOptional = jobService.fetchJob(jobResumeId.getJobId());

        if (jobOptional.isEmpty()) {
            return FormResult.EMPTY;
        }

        Job job = jobOptional.get();

        Map<String, ?> jobMetadata = job.getMetadata();

        if (job.getStatus() != Job.Status.STOPPED ||
            !jobResumeId.matches((String) jobMetadata.get(MetadataConstants.JOB_RESUME_ID))) {

            return FormResult.EMPTY;
        }

        TaskExecution taskExecution = taskExecutionService.getTaskExecution(
            MapUtils.getLong(jobMetadata, MetadataConstants.TASK_EXECUTION_RESUME_ID));

        Map<String, ?> taskExecutionMetadata = taskExecution.getMetadata();

        ResponderAccess responderAccess = responderAccessResolver.resolve(
            job, jobResumeId, taskExecution, taskExecutionMetadata, responder);

        if (responderAccess == ResponderAccess.REFUSED || responderAccess == ResponderAccess.UNREADABLE) {
            return FormResult.REFUSED;
        }

        Map<String, Object> approvalForm = new HashMap<>(
            ApprovalFormParameters.getUnlocked(taskStateFacade, jobResumeId, taskExecution));

        Respondents.removeFrom(approvalForm);

        approvalForm.put(RESPONDENTS_RESTRICTED, responderAccess != ResponderAccess.UNRESTRICTED);

        Object environmentId = taskExecutionMetadata.get(ENVIRONMENT_ID_METADATA_KEY);

        if (environmentId != null) {
            approvalForm.put(ENVIRONMENT_ID_METADATA_KEY, environmentId);
        }

        return new FormResult(approvalForm, false);
    }

    private static boolean isCurrentTenant(JobResumeId jobResumeId) {
        return Objects.equals(jobResumeId.getTenantId(), TenantContext.getCurrentTenantId());
    }

    private static TransactionTemplate createReadOnlyTransactionTemplate(
        PlatformTransactionManager platformTransactionManager) {

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setReadOnly(true);

        return transactionTemplate;
    }

    private Optional<String> resolveInnerToken(String id) {
        ApprovalTokens approvalTokens = approvalTokensProvider.getIfAvailable();

        if (approvalTokens == null) {
            return Optional.of(id);
        }

        return approvalTokens.resolveInnerToken(id);
    }

    @SuppressFBWarnings("EI")
    private record FormResult(@Nullable Map<String, ?> approvalForm, boolean refused) {

        private static final FormResult EMPTY = new FormResult(null, false);
        private static final FormResult REFUSED = new FormResult(null, true);
    }
}
