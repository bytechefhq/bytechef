/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppAgentFacade {

    List<AppAgentDTO> getAppAgents(long appId);

    List<AppAgentDTO> getAppAgents(long appId, Map<String, AgentNeed> agentNeeds);

    List<AppAgentDTO> getAppInstanceAgents(long appInstanceId);

    List<AppAgentDTO> getAppInstanceAgents(long appInstanceId, int projectVersion, AppNeedChoices choices);

    List<AppBindableAgentDTO> getBindableAgents(long appInstanceId);

    List<AppBindableAgentDTO> getWorkspaceAgentDeployments(long workspaceId, @Nullable Long projectId);

    List<AppBindableAgentDTO> getWorkspaceAgents(long workspaceId, @Nullable Long projectId);
}
