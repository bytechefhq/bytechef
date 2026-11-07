/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.util.Mode;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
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

    private static final String VIEWER_ROLE = "VIEWER";

    private final AiHubPinnedToolCallbacks pinnedToolCallbacks;
    private final ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider;
    private final AiHubToolApprovalRuleService ruleService;
    private final WorkspaceAccessChecker workspaceAccessChecker;
    private final AiHubToolApprovalPolicy toolApprovalPolicy;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalRuleFacadeImpl(
        AiHubPinnedToolCallbacks pinnedToolCallbacks,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider, AiHubToolApprovalRuleService ruleService,
        WorkspaceAccessChecker workspaceAccessChecker, AiHubToolApprovalPolicy toolApprovalPolicy) {

        this.pinnedToolCallbacks = pinnedToolCallbacks;
        this.globalToolCatalogProvider = globalToolCatalogProvider;
        this.ruleService = ruleService;
        this.workspaceAccessChecker = workspaceAccessChecker;
        this.toolApprovalPolicy = toolApprovalPolicy;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubToolApprovalRule> getRules(long workspaceId) {
        if (!workspaceAccessChecker.hasWorkspaceRole(workspaceId, VIEWER_ROLE)) {
            throw new AccessDeniedException("Access denied to workspace " + workspaceId);
        }

        return ruleService.getRules(workspaceId);
    }

    @Override
    public List<String> getDefaultToolNames() {
        Stream<ToolCallback> pinnedToolCallbackStream = Arrays.stream(Mode.values())
            .flatMap(mode -> pinnedToolCallbacks.pinnedToolCallbacks(mode)
                .stream());
        Stream<ToolCallback> catalogToolCallbackStream = globalToolCatalogProvider.orderedStream()
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream());

        return Stream.concat(pinnedToolCallbackStream, catalogToolCallbackStream)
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
    public AiHubToolApprovalRule createRule(
        long workspaceId, AiHubToolApproval.ToolKind toolKind, String toolName, AiHubToolApprovalRule.Mode mode) {

        checkAdmin();

        if (toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("toolName is required");
        }

        if (toolKind != AiHubToolApproval.ToolKind.CATALOG) {
            throw new IllegalArgumentException("Only CATALOG tool approval rules are supported");
        }

        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        rule.setWorkspaceId(workspaceId);
        rule.setToolKind(toolKind);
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
    public void deleteRule(long workspaceId, long ruleId) {
        checkAdmin();

        ruleService.delete(workspaceId, ruleId);
    }

    private static void checkAdmin() {
        if (!SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {
            throw new AccessDeniedException("Managing tool approval rules requires the admin authority");
        }
    }
}
