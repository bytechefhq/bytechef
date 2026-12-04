/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow;

import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.component.ComponentHandler;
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
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRunResolver;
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

        this.componentDefinition = component("connectedUserWorkflow")
            .title("Connected User Workflow")
            .description("Lets an agent build and manage workflows for the connected user it is talking to.")
            .icon("path:assets/connected-user-workflow.svg")
            .categories(ComponentCategory.HELPERS)
            .actions(
                ConnectedUserWorkflowCreateWorkflowAction.of(connectedUserWorkflowResolver),
                ConnectedUserWorkflowUpdateWorkflowAction.of(connectedUserWorkflowResolver),
                ConnectedUserWorkflowListWorkflowsAction.of(connectedUserWorkflowResolver),
                ConnectedUserWorkflowEnableWorkflowAction.of(connectedUserWorkflowResolver),
                ConnectedUserWorkflowDisableWorkflowAction.of(connectedUserWorkflowResolver),
                ConnectedUserWorkflowRunWorkflowNowAction.of(connectedUserWorkflowResolver, principalJobFacadeProvider),
                ConnectedUserWorkflowDeleteWorkflowAction.of(connectedUserWorkflowResolver));
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }
}
