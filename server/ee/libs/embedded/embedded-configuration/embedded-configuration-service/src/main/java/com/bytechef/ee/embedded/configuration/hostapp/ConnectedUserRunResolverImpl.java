/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConnectedUserRunResolverImpl implements ConnectedUserRunResolver {

    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;
    private final ConnectedUserProjectService connectedUserProjectService;
    private final ConnectedUserService connectedUserService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ConnectedUserRunResolverImpl(
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver,
        ConnectedUserProjectService connectedUserProjectService, ConnectedUserService connectedUserService,
        ProjectWorkflowService projectWorkflowService) {

        this.connectedUserProjectDeploymentResolver = connectedUserProjectDeploymentResolver;
        this.connectedUserProjectService = connectedUserProjectService;
        this.connectedUserService = connectedUserService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public Optional<ConnectedUserRun> resolve(ActionContextAware actionContext) {
        String workflowId = actionContext.getWorkflowId();

        if (actionContext.getPlatformType() != PlatformType.AUTOMATION || workflowId == null) {
            return Optional.empty();
        }

        if (actionContext.isEditorEnvironment()) {
            return resolveEditorRun(workflowId);
        }

        Long projectDeploymentId = actionContext.getJobPrincipalId();

        if (projectDeploymentId == null) {
            return Optional.empty();
        }

        return resolveDeployedRun(projectDeploymentId, workflowId);
    }

    private Optional<ConnectedUserRun> resolveDeployedRun(long projectDeploymentId, String workflowId) {
        Map<Long, Long> connectedUserIds = connectedUserProjectDeploymentResolver.getConnectedUserIds(
            List.of(projectDeploymentId));

        Long connectedUserId = connectedUserIds.get(projectDeploymentId);

        if (connectedUserId == null) {
            return Optional.empty();
        }

        String workflowUuid = projectWorkflowService.getProjectWorkflowUuid(projectDeploymentId, workflowId);

        return Optional.of(toConnectedUserRun(connectedUserId, workflowUuid));
    }

    private Optional<ConnectedUserRun> resolveEditorRun(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        Optional<ConnectedUserProject> connectedUserProjectOptional =
            connectedUserProjectService.fetchProjectConnectedUserProject(projectWorkflow.getProjectId());

        return connectedUserProjectOptional.map(
            connectedUserProject -> toConnectedUserRun(
                connectedUserProject.getConnectedUserId(), projectWorkflow.getUuidAsString()));
    }

    private ConnectedUserRun toConnectedUserRun(long connectedUserId, String workflowUuid) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        return new ConnectedUserRun(
            connectedUserId, connectedUser.getExternalId(), connectedUser.getEnvironment(), workflowUuid);
    }
}
