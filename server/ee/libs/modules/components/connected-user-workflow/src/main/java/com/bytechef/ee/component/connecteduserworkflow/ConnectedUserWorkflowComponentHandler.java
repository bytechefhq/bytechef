/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow;

import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowCreateWorkflowAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowDeleteWorkflowAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowDisableWorkflowAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowEnableWorkflowAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowListWorkflowsAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowRunWorkflowNowAction;
import com.bytechef.ee.component.connecteduserworkflow.action.ConnectedUserWorkflowUpdateWorkflowAction;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("connectedUserWorkflow_v1_ComponentHandler")
@ConditionalOnEEVersion
public class ConnectedUserWorkflowComponentHandler implements ComponentHandler {

    private final ComponentDefinition componentDefinition;

    public ConnectedUserWorkflowComponentHandler(
        ObjectProvider<ConnectedUserWorkflowFacade> connectedUserWorkflowFacadeProvider,
        ConnectedUserRunResolver connectedUserRunResolver,
        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider) {

        ConnectedUserWorkflowResolver connectedUserWorkflowResolver = new ConnectedUserWorkflowResolver(
            connectedUserRunResolver, connectedUserWorkflowFacadeProvider);

        ActionDefinition createWorkflowAction = ConnectedUserWorkflowCreateWorkflowAction.of(
            connectedUserWorkflowResolver);
        ActionDefinition updateWorkflowAction = ConnectedUserWorkflowUpdateWorkflowAction.of(
            connectedUserWorkflowResolver);
        ActionDefinition listWorkflowsAction = ConnectedUserWorkflowListWorkflowsAction.of(
            connectedUserWorkflowResolver);
        ActionDefinition enableWorkflowAction = ConnectedUserWorkflowEnableWorkflowAction.of(
            connectedUserWorkflowResolver);
        ActionDefinition disableWorkflowAction = ConnectedUserWorkflowDisableWorkflowAction.of(
            connectedUserWorkflowResolver);
        ActionDefinition runWorkflowNowAction = ConnectedUserWorkflowRunWorkflowNowAction.of(
            connectedUserWorkflowResolver, principalJobFacadeProvider);
        ActionDefinition deleteWorkflowAction = ConnectedUserWorkflowDeleteWorkflowAction.of(
            connectedUserWorkflowResolver);

        this.componentDefinition = component("connectedUserWorkflow")
            .title("Connected User Workflow")
            .description("Lets an agent build and manage workflows for the connected user it is talking to.")
            .icon("path:assets/connected-user-workflow.svg")
            .categories(ComponentCategory.HELPERS)
            .actions(
                createWorkflowAction, updateWorkflowAction, listWorkflowsAction, enableWorkflowAction,
                disableWorkflowAction, runWorkflowNowAction, deleteWorkflowAction)
            .clusterElements(
                tool(createWorkflowAction), tool(updateWorkflowAction), tool(listWorkflowsAction),
                tool(enableWorkflowAction), tool(disableWorkflowAction), tool(runWorkflowNowAction),
                tool(deleteWorkflowAction));
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }
}
