/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubToolApprovalRuleFacadeImpl implements AiHubToolApprovalRuleFacade {

    private final AiHubAgents agents;
    private final ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider;
    private final AiHubToolApprovalRuleService ruleService;
    private final AiHubToolApprovalPolicy toolApprovalPolicy;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalRuleFacadeImpl(
        AiHubAgents agents, ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        AiHubToolApprovalRuleService ruleService,
        AiHubToolApprovalPolicy toolApprovalPolicy) {

        this.agents = agents;
        this.globalToolCatalogProvider = globalToolCatalogProvider;
        this.ruleService = ruleService;
        this.toolApprovalPolicy = toolApprovalPolicy;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    @Transactional(readOnly = true)
    public List<AiHubToolApprovalRule> getRules(long workspaceId) {
        return ruleService.getRules(workspaceId);
    }

    @Override
    @PreAuthorize("isPlatformUser()")
    public List<String> getDefaultToolNames() {
        List<AiHubSpringAIAgent> allAgents = agents.getAll();

        Stream<ToolCallback> agentToolCallbackStream = allAgents.stream()
            .flatMap(agent -> agent.getUnwrappedToolCallbacks()
                .stream());
        Stream<ToolCallback> catalogToolCallbackStream = globalToolCatalogProvider.orderedStream()
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream());

        return Stream.concat(agentToolCallbackStream, catalogToolCallbackStream)
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .filter(toolApprovalPolicy::isGatedByDefault)
            .distinct()
            .sorted()
            .toList();
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED, data = {
        @AuditData(key = "action", value = "'created'"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "ruleId", value = "#result?.id"),
        @AuditData(key = "toolName", value = "#result?.toolName"),
        @AuditData(key = "mode", value = "#mode")
    })
    @PreAuthorize("isTenantAdmin()")
    public AiHubToolApprovalRule createRule(long workspaceId, String toolName, AiHubToolApprovalRule.Mode mode) {

        if (toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("toolName is required");
        }

        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        rule.setWorkspaceId(workspaceId);
        rule.setToolName(toolName.trim());
        rule.setMode(mode);

        return ruleService.save(rule);
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "action", value = "'deleted'"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "ruleId", value = "#ruleId")
    })
    @PreAuthorize("isTenantAdmin()")
    public void deleteRule(long workspaceId, long ruleId) {
        ruleService.delete(workspaceId, ruleId);
    }
}
