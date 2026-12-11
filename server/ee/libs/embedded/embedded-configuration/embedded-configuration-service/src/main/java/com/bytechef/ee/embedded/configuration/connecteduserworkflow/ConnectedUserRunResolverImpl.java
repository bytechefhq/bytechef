/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
public class ConnectedUserRunResolverImpl implements ConnectedUserRunResolver {

    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;
    private final ConnectedUserProjectService connectedUserProjectService;
    private final ConnectedUserService connectedUserService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ConnectedUserRunResolverImpl(
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver,
        ConnectedUserProjectService connectedUserProjectService, ConnectedUserService connectedUserService,
        ProjectDeploymentService projectDeploymentService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.connectedUserProjectDeploymentResolver = connectedUserProjectDeploymentResolver;
        this.connectedUserProjectService = connectedUserProjectService;
        this.connectedUserService = connectedUserService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    public Optional<ConnectedUserRun> resolve(ActionContextAware actionContext) {
        String workflowId = actionContext.getWorkflowId();

        if (workflowId == null) {
            return resolveAuthenticatedRun();
        }

        if (actionContext.getPlatformType() != PlatformType.AUTOMATION) {
            return Optional.empty();
        }

        Optional<ConnectedUserRun> connectedUserRunOptional = resolveRun(actionContext, workflowId);

        if (connectedUserRunOptional.isPresent()) {
            ConnectedUserWorkflowToolParameters.checkTargetIsFixed(workflowService.getWorkflow(workflowId));
        }

        return connectedUserRunOptional;
    }

    private Optional<ConnectedUserRun> resolveRun(ActionContextAware actionContext, String workflowId) {
        if (actionContext.isEditorEnvironment()) {
            return resolveEditorRun(workflowId);
        }

        Long projectDeploymentId = actionContext.getJobPrincipalId();

        if (projectDeploymentId == null) {
            return Optional.empty();
        }

        return resolveDeployedRun(projectDeploymentId, workflowId);
    }

    private Optional<ConnectedUserRun> resolveAuthenticatedRun() {
        Optional<ConnectedUserAuthentication> connectedUserAuthenticationOptional =
            ConnectedUserAuthentications.fetchCurrent();

        if (connectedUserAuthenticationOptional.isEmpty()) {
            return Optional.empty();
        }

        ConnectedUserAuthentication connectedUserAuthentication = connectedUserAuthenticationOptional.get();

        long connectedUserId = connectedUserAuthentication.connectedUserId();

        if (connectedUserId <= 0) {
            return Optional.empty();
        }

        return Optional.of(toConnectedUserRun(connectedUserId, null));
    }

    private Optional<ConnectedUserRun> resolveDeployedRun(long projectDeploymentId, String workflowId) {
        Map<Long, Long> connectedUserIds = connectedUserProjectDeploymentResolver.getConnectedUserIds(
            List.of(projectDeploymentId));

        Long connectedUserId = connectedUserIds.get(projectDeploymentId);

        if (connectedUserId == null) {
            return Optional.empty();
        }

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        if (!Objects.equals(projectWorkflow.getProjectId(), projectDeployment.getProjectId())) {
            return Optional.empty();
        }

        return Optional.of(toConnectedUserRun(connectedUserId, projectWorkflow.getUuidAsString()));
    }

    private Optional<ConnectedUserRun> resolveEditorRun(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        Optional<ConnectedUserProject> connectedUserProjectOptional =
            connectedUserProjectService.fetchProjectConnectedUserProject(projectWorkflow.getProjectId());

        return connectedUserProjectOptional.map(
            connectedUserProject -> toConnectedUserRun(
                connectedUserProject.getConnectedUserId(), projectWorkflow.getUuidAsString()));
    }

    private ConnectedUserRun toConnectedUserRun(long connectedUserId, @Nullable String workflowUuid) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        return new ConnectedUserRun(
            connectedUserId, connectedUser.getExternalId(), connectedUser.getEnvironment(), workflowUuid);
    }
}
