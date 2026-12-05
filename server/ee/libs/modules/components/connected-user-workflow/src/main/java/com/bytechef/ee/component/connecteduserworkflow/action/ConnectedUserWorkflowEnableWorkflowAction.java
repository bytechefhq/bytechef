/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowProperties;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowResolver;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.platform.component.definition.ActionContextAware;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowEnableWorkflowAction {

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowEnableWorkflowAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowEnableWorkflowAction workflowAction =
            new ConnectedUserWorkflowEnableWorkflowAction(connectedUserWorkflowResolver);

        return action("enableWorkflow")
            .title("Enable Workflow")
            .description(
                "Turns on one of the user's workflows. Only call it after the user said yes, with the confirmation " +
                    "token from the summary.")
            .properties(ConnectedUserWorkflowProperties.withConnectedUserWorkflowTarget(
                ConnectedUserWorkflowProperties.workflowUuid(),
                string(ConnectedUserWorkflowProperties.CONFIRMATION_TOKEN)
                    .label("Confirmation Token")
                    .description("The confirmation token that came with the summary of the workflow.")
                    .required(true)))
            .perform(workflowAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, ConnectedUserWorkflowProperties.getConnectedUserWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(ConnectedUserWorkflowProperties.WORKFLOW_UUID),
            inputParameters.getString(ConnectedUserWorkflowProperties.CONFIRMATION_TOKEN));

        return ConnectedUserWorkflowResults.toMap(connectedUserWorkflowResultDTO);
    }
}
