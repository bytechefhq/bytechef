/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ai.agent.security.AgentAccessRestriction;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AiHubWorkspaceAccessTestSupport {

    private AiHubWorkspaceAccessTestSupport() {
    }

    static AiHubWorkspaceAccess workspaceAccess(WorkspaceAccessChecker workspaceAccessChecker) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        AgentAccessRestriction agentAccessRestriction = RestrictedAuthentication.class::isInstance;

        beanFactory.addBean("agentAccessRestriction", agentAccessRestriction);

        return new AiHubWorkspaceAccess(
            workspaceAccessChecker, beanFactory.getBeanProvider(AgentAccessRestriction.class));
    }

    interface RestrictedAuthentication extends Authentication {
    }
}
