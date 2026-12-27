/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.job.workspace;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class JobPrincipalWorkspaceResolver {

    private static final String CACHE_NAME =
        "com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver.workspaceId";

    private static final String WORKFLOW_CACHE_NAME =
        "com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver.workflowWorkspaceId";

    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor;

    @SuppressFBWarnings("EI2")
    public JobPrincipalWorkspaceResolver(JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor) {
        this.jobPrincipalWorkspaceAccessor = jobPrincipalWorkspaceAccessor;
    }

    @Cacheable(cacheNames = CACHE_NAME, unless = "#result == null")
    public @Nullable Long resolve(@Nullable PlatformType platformType, @Nullable Long jobPrincipalId) {
        if (platformType != PlatformType.AUTOMATION || jobPrincipalId == null) {
            return null;
        }

        return jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(jobPrincipalId);
    }

    @Cacheable(cacheNames = WORKFLOW_CACHE_NAME, unless = "#result == null")
    public @Nullable Long resolveByWorkflowId(@Nullable PlatformType platformType, @Nullable String workflowId) {
        if ((platformType != null && platformType != PlatformType.AUTOMATION) || workflowId == null) {
            return null;
        }

        return jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId(workflowId);
    }
}
