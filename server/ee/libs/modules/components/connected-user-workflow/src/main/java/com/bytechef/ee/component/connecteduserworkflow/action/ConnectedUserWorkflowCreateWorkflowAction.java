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
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.facade.ChatWorkflowFacade;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.platform.component.definition.ActionContextAware;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowCreateWorkflowAction {

    static final String PROMPT = "prompt";

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowCreateWorkflowAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowCreateWorkflowAction workflowAction =
            new ConnectedUserWorkflowCreateWorkflowAction(connectedUserWorkflowResolver);

        return action("createWorkflow")
            .title("Create Workflow")
            .description(
                "Builds a workflow for the user from a plain language request and returns its summary. Show the " +
                    "summary to the user and ask whether to turn it on.")
            .properties(ConnectedUserWorkflowProperties.withChatWorkflowTarget(
                string(PROMPT)
                    .label("Prompt")
                    .description("What the user wants the workflow to do and when it should run.")
                    .required(true)))
            .perform(workflowAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ChatWorkflowFacade chatWorkflowFacade = connectedUserWorkflowResolver.getChatWorkflowFacade();

        ChatWorkflowResultDTO chatWorkflowResultDTO = chatWorkflowFacade.build(
            connectedUserRun, ConnectedUserWorkflowProperties.getChatWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(PROMPT));

        return ConnectedUserWorkflowResults.toMap(chatWorkflowResultDTO);
    }
}
