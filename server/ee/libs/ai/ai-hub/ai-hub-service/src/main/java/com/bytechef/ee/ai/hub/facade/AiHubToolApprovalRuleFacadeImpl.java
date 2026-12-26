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

    private final AiHubAgents aiHubAgents;
    private final ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider;
    private final AiHubToolApprovalRuleService aiHubToolApprovalRuleService;
    private final AiHubToolApprovalPolicy aiHubToolApprovalPolicy;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalRuleFacadeImpl(
        AiHubAgents aiHubAgents, ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        AiHubToolApprovalRuleService aiHubToolApprovalRuleService,
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy) {

        this.aiHubAgents = aiHubAgents;
        this.globalToolCatalogProvider = globalToolCatalogProvider;
        this.aiHubToolApprovalRuleService = aiHubToolApprovalRuleService;
        this.aiHubToolApprovalPolicy = aiHubToolApprovalPolicy;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    @Transactional(readOnly = true)
    public List<AiHubToolApprovalRule> getRules(long workspaceId) {
        return aiHubToolApprovalRuleService.getRules(workspaceId);
    }

    @Override
    @PreAuthorize("isPlatformUser()")
    public List<String> getDefaultToolNames() {
        List<AiHubSpringAIAgent> allAgents = aiHubAgents.getAll();

        Stream<ToolCallback> agentToolCallbackStream = allAgents.stream()
            .flatMap(agent -> agent.getUnwrappedToolCallbacks()
                .stream());
        Stream<ToolCallback> catalogToolCallbackStream = globalToolCatalogProvider.orderedStream()
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream());

        return Stream.concat(agentToolCallbackStream, catalogToolCallbackStream)
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .filter(aiHubToolApprovalPolicy::isGatedByDefault)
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

        String trimmedToolName = toolName.trim();

        if (mode == AiHubToolApprovalRule.Mode.EXEMPT && !aiHubToolApprovalPolicy.isExemptible(trimmedToolName)) {
            throw new IllegalArgumentException(
                "The tool %s always needs the approval of a person and cannot be exempted".formatted(trimmedToolName));
        }

        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setWorkspaceId(workspaceId);
        aiHubToolApprovalRule.setToolName(trimmedToolName);
        aiHubToolApprovalRule.setMode(mode);

        return aiHubToolApprovalRuleService.save(aiHubToolApprovalRule);
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "action", value = "'deleted'"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "ruleId", value = "#ruleId")
    })
    @PreAuthorize("isTenantAdmin()")
    public void deleteRule(long workspaceId, long ruleId) {
        aiHubToolApprovalRuleService.delete(workspaceId, ruleId);
    }
}
