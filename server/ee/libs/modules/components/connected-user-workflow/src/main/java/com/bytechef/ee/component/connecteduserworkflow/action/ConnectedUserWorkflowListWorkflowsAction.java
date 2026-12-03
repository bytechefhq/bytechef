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
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.ChatWorkflowFacade;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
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
    static final String CHAT = "CHAT";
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
            .description("Lists the user's workflows built in this chat, or all of the user's chat-built workflows.")
            .properties(
                ConnectedUserWorkflowProperties.chatId(),
                string(SCOPE)
                    .label("Scope")
                    .description("CHAT lists the workflows of this chat, ALL lists the workflows of every chat.")
                    .options(option("Chat", CHAT), option("All", ALL))
                    .defaultValue(CHAT))
            .perform(listWorkflowsAction::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        String chatId = null;

        if (!ALL.equals(inputParameters.getString(SCOPE, CHAT))) {
            chatId = inputParameters.getRequiredString(ConnectedUserWorkflowProperties.CHAT_ID);
        }

        ChatWorkflowFacade chatWorkflowFacade = connectedUserWorkflowResolver.getChatWorkflowFacade();

        List<Map<String, Object>> workflows = new ArrayList<>();

        for (ChatWorkflowDTO chatWorkflowDTO : chatWorkflowFacade.getWorkflows(connectedUserRun, chatId)) {
            workflows.add(toMap(chatWorkflowDTO));
        }

        return workflows;
    }

    private static Map<String, Object> toMap(ChatWorkflowDTO chatWorkflowDTO) {
        Map<String, Object> workflow = new LinkedHashMap<>();

        Instant nextRun = chatWorkflowDTO.nextRun();

        workflow.put("workflowUuid", chatWorkflowDTO.workflowUuid());
        workflow.put("name", chatWorkflowDTO.name());
        workflow.put("status", String.valueOf(chatWorkflowDTO.status()));
        workflow.put("nextRun", nextRun == null ? null : ConnectedUserWorkflowProperties.formatTime(nextRun));
        workflow.put("lastRunStatus", chatWorkflowDTO.lastRunStatus());

        return workflow;
    }
}
