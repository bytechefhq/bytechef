/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.agent;

import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppAgentResolver {

    ResolvedAgent getAgent(long workspaceId, Environment environment, AgentReach agentReach);

    Optional<ResolvedAgent> resolve(
        long workspaceId, Environment environment, long projectDeploymentId, AgentNeed need);

    @SuppressFBWarnings("EI")
    record ResolvedAgent(
        long projectDeploymentId, String workflowId, String triggerName, String label,
        Map<String, Object> deploymentInputs) {
    }
}
