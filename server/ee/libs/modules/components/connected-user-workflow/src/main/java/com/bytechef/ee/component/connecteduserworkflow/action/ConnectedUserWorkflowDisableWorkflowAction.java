/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import static com.bytechef.component.definition.ComponentDsl.action;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowProperties;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.component.definition.ActionContextAware;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowDisableWorkflowAction {

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowDisableWorkflowAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowDisableWorkflowAction workflowAction =
            new ConnectedUserWorkflowDisableWorkflowAction(connectedUserWorkflowResolver);

        return action("disableWorkflow")
            .title("Disable Workflow")
            .description(
                "Pauses one of the user's workflows. It stays saved and can be turned on again.")
            .properties(ConnectedUserWorkflowProperties.withConnectedUserWorkflowTarget(
                ConnectedUserWorkflowProperties.workflowUuid()))
            .perform(workflowAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = connectedUserWorkflowFacade.disable(
            connectedUserRun, ConnectedUserWorkflowProperties.getConnectedUserWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(ConnectedUserWorkflowProperties.WORKFLOW_UUID));

        return ConnectedUserWorkflowResults.toMap(connectedUserWorkflowResultDTO);
    }
}
