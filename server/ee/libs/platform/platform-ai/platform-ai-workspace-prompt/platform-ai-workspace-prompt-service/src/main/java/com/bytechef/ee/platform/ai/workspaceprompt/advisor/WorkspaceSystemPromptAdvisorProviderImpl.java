/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.advisor;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.service.WorkspaceSystemPromptService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.workspaceprompt.WorkspaceSystemPromptAdvisorProvider;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceSystemPromptAdvisorProviderImpl implements WorkspaceSystemPromptAdvisorProvider {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceSystemPromptAdvisorProviderImpl.class);

    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor;
    private final JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver;
    private final WorkspaceSystemPromptService workspaceSystemPromptService;

    @SuppressFBWarnings("EI2")
    public WorkspaceSystemPromptAdvisorProviderImpl(
        JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor,
        JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver,
        WorkspaceSystemPromptService workspaceSystemPromptService) {

        this.jobPrincipalWorkspaceAccessor = jobPrincipalWorkspaceAccessor;
        this.jobPrincipalWorkspaceResolver = jobPrincipalWorkspaceResolver;
        this.workspaceSystemPromptService = workspaceSystemPromptService;
    }

    @Override
    public Optional<Advisor> getAdvisor(
        @Nullable PlatformType platformType, @Nullable Long jobPrincipalId, @Nullable String workflowId) {

        try {
            return fetchWorkspaceSystemPrompt(platformType, jobPrincipalId, workflowId)
                .map(WorkspaceSystemPrompt::prompt)
                .map(WorkspaceSystemPromptAdvisor::new);
        } catch (RuntimeException exception) {
            log.error(
                "The workspace system prompt could not be read, the AI agent runs without it (jobPrincipalId={}, " +
                    "workflowId={})",
                jobPrincipalId, workflowId, exception);

            return Optional.empty();
        }
    }

    private Optional<WorkspaceSystemPrompt> fetchWorkspaceSystemPrompt(
        @Nullable PlatformType platformType, @Nullable Long jobPrincipalId, @Nullable String workflowId) {

        Long workspaceId = jobPrincipalWorkspaceResolver.resolve(platformType, jobPrincipalId);

        if (workspaceId != null && jobPrincipalId != null) {
            return workspaceSystemPromptService.fetchWorkspaceSystemPrompt(workspaceId)
                .filter(_ -> !jobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(jobPrincipalId));
        }

        workspaceId = jobPrincipalWorkspaceResolver.resolveByWorkflowId(platformType, workflowId);

        if (workspaceId == null || workflowId == null) {
            return Optional.empty();
        }

        return workspaceSystemPromptService.fetchWorkspaceSystemPrompt(workspaceId)
            .filter(_ -> !jobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(workflowId));
    }
}
