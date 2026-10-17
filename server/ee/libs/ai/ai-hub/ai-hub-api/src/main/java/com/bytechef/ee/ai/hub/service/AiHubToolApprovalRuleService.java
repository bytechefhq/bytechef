/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalRuleService {

    List<AiHubToolApprovalRule> getRules(long workspaceId);

    AiHubToolApprovalRule save(AiHubToolApprovalRule aiHubToolApprovalRule);

    void delete(long workspaceId, long ruleId);
}
