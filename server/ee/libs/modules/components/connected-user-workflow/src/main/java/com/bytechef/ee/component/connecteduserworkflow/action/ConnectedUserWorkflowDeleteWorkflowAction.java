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
public class ConnectedUserWorkflowDeleteWorkflowAction {

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowDeleteWorkflowAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowDeleteWorkflowAction workflowAction =
            new ConnectedUserWorkflowDeleteWorkflowAction(connectedUserWorkflowResolver);

        return action("deleteWorkflow")
            .title("Delete Workflow")
            .description(
                "Deletes one of the user's workflows. Call it without a confirmation token first, ask the user to " +
                    "confirm, then call it again with the token it returned.")
            .properties(ConnectedUserWorkflowProperties.withConnectedUserWorkflowTarget(
                ConnectedUserWorkflowProperties.workflowUuid(),
                string(ConnectedUserWorkflowProperties.CONFIRMATION_TOKEN)
                    .label("Confirmation Token")
                    .description("The confirmation token returned by the first call, once the user said yes.")))
            .perform(workflowAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = connectedUserWorkflowFacade.delete(
            connectedUserRun, ConnectedUserWorkflowProperties.getConnectedUserWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(ConnectedUserWorkflowProperties.WORKFLOW_UUID),
            inputParameters.getString(ConnectedUserWorkflowProperties.CONFIRMATION_TOKEN));

        return ConnectedUserWorkflowResults.toMap(connectedUserWorkflowResultDTO);
    }
}
