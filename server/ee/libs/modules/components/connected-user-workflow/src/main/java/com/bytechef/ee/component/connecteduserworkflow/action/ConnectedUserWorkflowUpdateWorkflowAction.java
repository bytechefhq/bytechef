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
public class ConnectedUserWorkflowUpdateWorkflowAction {

    static final String CHANGE = "change";

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowUpdateWorkflowAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowUpdateWorkflowAction workflowAction =
            new ConnectedUserWorkflowUpdateWorkflowAction(connectedUserWorkflowResolver);

        return action("updateWorkflow")
            .title("Update Workflow")
            .description(
                "Changes one of the user's workflows from a plain language request and returns the new summary. A " +
                    "workflow that is on keeps running with the change.")
            .properties(ConnectedUserWorkflowProperties.withConnectedUserWorkflowTarget(
                ConnectedUserWorkflowProperties.workflowUuid(), string(CHANGE)
                    .label("Change")
                    .description("What the user wants to change.")
                    .required(true)))
            .perform(workflowAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = connectedUserWorkflowFacade.update(
            connectedUserRun, ConnectedUserWorkflowProperties.getConnectedUserWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(ConnectedUserWorkflowProperties.WORKFLOW_UUID),
            inputParameters.getRequiredString(CHANGE));

        return ConnectedUserWorkflowResults.toMap(connectedUserWorkflowResultDTO);
    }
}
