/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowProperties;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.component.definition.ActionContextAware;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowListWorkflowsAction {

    static final String ALL = "ALL";
    static final String GROUP = "GROUP";
    static final String SCOPE = "scope";

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowListWorkflowsAction(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
    }

    public static ModifiableActionDefinition of(ConnectedUserWorkflowResolver connectedUserWorkflowResolver) {
        ConnectedUserWorkflowListWorkflowsAction listWorkflowsAction = new ConnectedUserWorkflowListWorkflowsAction(
            connectedUserWorkflowResolver);

        return action("listWorkflows")
            .title("List Workflows")
            .description("Lists the user's workflows of this group, or every workflow an agent built for the user.")
            .properties(
                ConnectedUserWorkflowProperties.group(),
                string(SCOPE)
                    .label("Scope")
                    .description("GROUP lists the workflows of this group, ALL lists the workflows of every group.")
                    .options(option("Group", GROUP), option("All", ALL))
                    .defaultValue(GROUP))
            .perform(listWorkflowsAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        String group = null;

        if (!ALL.equals(inputParameters.getString(SCOPE, GROUP))) {
            group = inputParameters.getRequiredString(ConnectedUserWorkflowProperties.GROUP);
        }

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        List<Map<String, Object>> workflows = new ArrayList<>();

        for (ConnectedUserWorkflowDTO connectedUserWorkflowDTO : connectedUserWorkflowFacade
            .getWorkflows(connectedUserRun, group)) {
            workflows.add(toMap(connectedUserWorkflowDTO));
        }

        return workflows;
    }

    private static Map<String, Object> toMap(ConnectedUserWorkflowDTO connectedUserWorkflowDTO) {
        Map<String, Object> workflow = new LinkedHashMap<>();

        Instant nextRun = connectedUserWorkflowDTO.nextRun();

        workflow.put("workflowUuid", connectedUserWorkflowDTO.workflowUuid());
        workflow.put("name", connectedUserWorkflowDTO.name());
        workflow.put("status", String.valueOf(connectedUserWorkflowDTO.status()));
        workflow.put("nextRun", nextRun == null ? null : ConnectedUserWorkflowProperties.formatTime(nextRun));
        workflow.put("lastRunStatus", connectedUserWorkflowDTO.lastRunStatus());

        return workflow;
    }
}
