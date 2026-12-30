/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver.ConnectedUserJob;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.JobRestartGuard;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConnectedUserJobRestartGuard implements JobRestartGuard {

    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;
    private final IntegrationInstanceService integrationInstanceService;
    private final WorkflowExecutionRestartValidator workflowExecutionRestartValidator;

    @SuppressFBWarnings("EI")
    public ConnectedUserJobRestartGuard(
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver,
        IntegrationInstanceService integrationInstanceService,
        WorkflowExecutionRestartValidator workflowExecutionRestartValidator) {

        this.connectedUserProjectDeploymentResolver = connectedUserProjectDeploymentResolver;
        this.integrationInstanceService = integrationInstanceService;
        this.workflowExecutionRestartValidator = workflowExecutionRestartValidator;
    }

    @Override
    public Optional<String> fetchRefusalReason(Job job, WorkflowExecutionId workflowExecutionId) {
        long jobPrincipalId = workflowExecutionId.getJobPrincipalId();
        PlatformType type = workflowExecutionId.getType();

        Long connectedUserId = fetchConnectedUserId(jobPrincipalId, type);

        if (connectedUserId == null) {
            return Optional.empty();
        }

        try {
            workflowExecutionRestartValidator.validate(
                new ConnectedUserJob(job, connectedUserId, jobPrincipalId, type));
        } catch (WorkflowExecutionRestartException exception) {
            WorkflowExecutionRestartException.Reason reason = exception.getReason();

            return Optional.of(reason.name());
        }

        return Optional.empty();
    }

    private @Nullable Long fetchConnectedUserId(long jobPrincipalId, PlatformType type) {
        if (type == PlatformType.EMBEDDED) {
            IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
                jobPrincipalId);

            return integrationInstance.getConnectedUserId();
        }

        Map<Long, Long> connectedUserIds = connectedUserProjectDeploymentResolver.getConnectedUserIds(
            List.of(jobPrincipalId));

        return connectedUserIds.get(jobPrincipalId);
    }
}
