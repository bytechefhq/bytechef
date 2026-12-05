/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.ai.hub.approval.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubToolApprovalPolicyImpl implements AiHubToolApprovalPolicy {

    private static final Logger log = LoggerFactory.getLogger(AiHubToolApprovalPolicyImpl.class);

    private final ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider;
    private volatile @Nullable Set<String> defaultToolNames;
    private final AiHubToolApprovalRuleRepository ruleRepository;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalPolicyImpl(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AiHubToolApprovalRuleRepository ruleRepository) {

        this.agentToolCallbackContributorProvider = agentToolCallbackContributorProvider;
        this.ruleRepository = ruleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Decision decide(long workspaceId) {
        Set<String> required = new HashSet<>(getDefaultToolNames());
        Set<String> exempt = new HashSet<>();

        try {
            applyCatalogRules(ruleRepository.findAllByWorkspaceId(workspaceId), required, exempt);
        } catch (RuntimeException exception) {
            log.warn(
                "Tool approval policy lookup failed for workspace={}; gating built-in defaults only", workspaceId,
                exception);

            return new Decision(required, Set.of());
        }

        return new Decision(required, exempt);
    }

    @Override
    public boolean isGatedByDefault(String toolName) {
        Set<String> toolNames = getDefaultToolNames();

        return toolNames.contains(toolName) || AiHubToolApprovalDefaults.isGatedByPrefix(toolName);
    }

    private Set<String> getDefaultToolNames() {
        Set<String> toolNames = defaultToolNames;

        if (toolNames == null) {
            toolNames = agentToolCallbackContributorProvider.orderedStream()
                .flatMap(agentToolCallbackContributor -> Stream
                    .of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK)
                    .flatMap(scope -> agentToolCallbackContributor.getToolCallbacks(scope)
                        .stream()))
                .filter(ContributedToolCallback::approvalRequired)
                .map(ContributedToolCallback::name)
                .collect(Collectors.toUnmodifiableSet());

            defaultToolNames = toolNames;
        }

        return toolNames;
    }

    private static void applyCatalogRules(List<AiHubToolApprovalRule> rules, Set<String> required, Set<String> exempt) {
        for (AiHubToolApprovalRule rule : rules) {
            if (rule.getToolKind() != AiHubToolApproval.ToolKind.CATALOG) {
                continue;
            }

            if (rule.getMode() == AiHubToolApprovalRule.Mode.REQUIRE) {
                required.add(rule.getToolName());
            } else {
                exempt.add(rule.getToolName());
            }
        }
    }
}
