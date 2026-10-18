/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnAiHub
public class AiHubToolApprovalRuleGraphQlController {

    private final AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalRuleGraphQlController(
        AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade) {

        this.aiHubToolApprovalRuleFacade = aiHubToolApprovalRuleFacade;
    }

    @QueryMapping
    public List<AiHubToolApprovalRule> aiHubToolApprovalRules(@Argument long workspaceId) {
        return aiHubToolApprovalRuleFacade.getRules(workspaceId);
    }

    @QueryMapping
    public List<String> aiHubToolApprovalDefaultToolNames() {
        return aiHubToolApprovalRuleFacade.getDefaultToolNames();
    }

    @MutationMapping
    public AiHubToolApprovalRule createAiHubToolApprovalRule(
        @Argument long workspaceId, @Argument String toolName, @Argument AiHubToolApprovalRule.Mode mode) {

        return aiHubToolApprovalRuleFacade.createRule(workspaceId, toolName, mode);
    }

    @MutationMapping
    public boolean deleteAiHubToolApprovalRule(@Argument long workspaceId, @Argument long ruleId) {
        aiHubToolApprovalRuleFacade.deleteRule(workspaceId, ruleId);

        return true;
    }

    @SchemaMapping(typeName = "AiHubToolApprovalRule", field = "mode")
    public String toolApprovalRuleMode(AiHubToolApprovalRule aiHubToolApprovalRule) {
        return aiHubToolApprovalRule.getMode()
            .name();
    }
}
