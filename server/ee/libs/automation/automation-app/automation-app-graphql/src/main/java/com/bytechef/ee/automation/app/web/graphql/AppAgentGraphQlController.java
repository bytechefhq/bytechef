/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.web.graphql.AppConfirmedNeedsGraphQlController.AppNeedChoicesInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppAgentNeedInput;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppAgentGraphQlController {

    private final AppAgentFacade appAgentFacade;

    @SuppressFBWarnings("EI")
    AppAgentGraphQlController(AppAgentFacade appAgentFacade) {
        this.appAgentFacade = appAgentFacade;
    }

    @QueryMapping
    public List<AppAgentDTO> appAgents(@Argument long appId, @Argument @Nullable List<AppAgentNeedInput> agents) {
        return agents == null
            ? appAgentFacade.getAppAgents(appId)
            : appAgentFacade.getAppAgents(appId, AppDraftGraphQlController.toAgentNeeds(agents));
    }

    @QueryMapping
    public List<AppBindableAgentDTO> appBindableAgents(@Argument long appInstanceId) {
        return appAgentFacade.getBindableAgents(appInstanceId);
    }

    @QueryMapping
    public List<AppAgentDTO> appInstanceAgents(
        @Argument long appInstanceId, @Argument @Nullable Integer projectVersion,
        @Argument @Nullable AppNeedChoicesInput choices) {

        if (projectVersion == null) {
            return appAgentFacade.getAppInstanceAgents(appInstanceId);
        }

        return appAgentFacade.getAppInstanceAgents(
            appInstanceId, projectVersion,
            choices == null ? AppNeedChoices.empty() : AppConfirmedNeedsGraphQlController.toNeedChoices(choices));
    }

    @QueryMapping
    public List<AppBindableAgentDTO> workspaceAppAgents(
        @Argument long workspaceId, @Argument @Nullable Long projectId) {

        return appAgentFacade.getWorkspaceAgents(workspaceId, projectId);
    }
}
