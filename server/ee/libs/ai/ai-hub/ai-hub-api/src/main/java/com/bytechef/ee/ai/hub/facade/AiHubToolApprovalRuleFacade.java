/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalRuleFacade {

    List<AiHubToolApprovalRule> getRules(long workspaceId);

    List<String> getDefaultToolNames();

    AiHubToolApprovalRule createRule(
        long workspaceId, String toolName, AiHubToolApprovalRule.Mode mode);

    void deleteRule(long workspaceId, long ruleId);
}
