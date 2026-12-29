/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowConfigurationChecker {

    private final ComponentConnectionFacade componentConnectionFacade;
    private final WorkflowService workflowService;

    WorkflowConfigurationChecker(
        ComponentConnectionFacade componentConnectionFacade, WorkflowService workflowService) {

        this.componentConnectionFacade = componentConnectionFacade;
        this.workflowService = workflowService;
    }

    boolean requiresConfiguration(
        String workflowId, Map<String, ?> inputs, List<ProjectDeploymentWorkflowConnection> connections) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        boolean requiresInput = workflow.getInputs()
            .stream()
            .filter(Workflow.Input::required)
            .anyMatch(input -> isBlank(inputs.get(input.name())));

        if (requiresInput) {
            return true;
        }

        boolean triggerRequiresConnection = WorkflowTrigger.of(workflow)
            .stream()
            .flatMap(workflowTrigger -> CollectionUtils.stream(
                componentConnectionFacade.getComponentConnections(workflow.getId(), workflowTrigger)))
            .anyMatch(componentConnection -> isUnsetRequiredConnection(componentConnection, connections));

        if (triggerRequiresConnection) {
            return true;
        }

        return workflow.getTasks(true)
            .stream()
            .flatMap(
                workflowTask -> CollectionUtils.stream(
                    componentConnectionFacade.getComponentConnections(workflow.getId(), workflowTask)))
            .anyMatch(componentConnection -> isUnsetRequiredConnection(componentConnection, connections));
    }

    private static boolean isBlank(@Nullable Object value) {
        if (value instanceof String string) {
            return string.isBlank();
        }

        return value == null;
    }

    private static boolean isUnsetRequiredConnection(
        ComponentConnection componentConnection, List<ProjectDeploymentWorkflowConnection> connections) {

        if (!componentConnection.required()) {
            return false;
        }

        return connections.stream()
            .noneMatch(connection -> Objects.equals(
                connection.getWorkflowNodeName(), componentConnection.workflowNodeName()) &&
                Objects.equals(connection.getWorkflowConnectionKey(), componentConnection.key()));
    }
}
