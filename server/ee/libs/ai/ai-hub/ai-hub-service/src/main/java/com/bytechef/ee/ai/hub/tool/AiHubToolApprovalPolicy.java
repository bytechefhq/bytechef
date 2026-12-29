/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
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
public class AiHubToolApprovalPolicy {

    private final ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider;
    private volatile @Nullable Set<String> defaultToolNames;
    private final AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalPolicy(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository) {

        this.agentToolCallbackContributorProvider = agentToolCallbackContributorProvider;
        this.aiHubToolApprovalRuleRepository = aiHubToolApprovalRuleRepository;
    }

    public static boolean isAlwaysGated(String toolName) {
        return CallMcpServerToolToolCallback.TOOL_NAME.equals(toolName);
    }

    @Transactional(readOnly = true)
    public Decision decide(long workspaceId) {
        Set<String> required = new HashSet<>(getDefaultToolNames());
        Set<String> exempt = new HashSet<>();

        for (AiHubToolApprovalRule aiHubToolApprovalRule : aiHubToolApprovalRuleRepository
            .findAllByWorkspaceId(workspaceId)) {
            if (aiHubToolApprovalRule.getMode() == AiHubToolApprovalRule.Mode.REQUIRE) {
                required.add(aiHubToolApprovalRule.getToolName());
            } else {
                exempt.add(aiHubToolApprovalRule.getToolName());
            }
        }

        return new Decision(required, exempt);
    }

    public boolean isGatedByDefault(String toolName) {
        Set<String> toolNames = getDefaultToolNames();

        return isAlwaysGated(toolName) || toolNames.contains(toolName) ||
            ToolApprovalDefaults.isGatedByPrefix(toolName);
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

    public record Decision(Set<String> required, Set<String> exempt) {

        public Decision {
            required = Set.copyOf(required);
            exempt = Set.copyOf(exempt);
        }

        public boolean isGated(String toolName) {
            if (isAlwaysGated(toolName)) {
                return true;
            }

            if (exempt.contains(toolName)) {
                return false;
            }

            return required.contains(toolName) || ToolApprovalDefaults.isGatedByPrefix(toolName);
        }

        public boolean isComponentToolGated(String toolName, String clusterElementName) {
            if (exempt.contains(toolName)) {
                return false;
            }

            return required.contains(toolName) || ToolApprovalDefaults.isComponentToolGatedByDefault(
                clusterElementName);
        }
    }
}
