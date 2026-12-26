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
import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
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
    private volatile @Nullable Map<String, ToolArgumentCheck> argumentChecks;
    private volatile @Nullable Set<String> defaultToolNames;
    private volatile @Nullable Set<String> notExemptibleToolNames;
    private final AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalPolicy(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository) {

        this.agentToolCallbackContributorProvider = agentToolCallbackContributorProvider;
        this.aiHubToolApprovalRuleRepository = aiHubToolApprovalRuleRepository;
    }

    @Transactional(readOnly = true)
    public Decision decide(long workspaceId) {
        Set<String> required = new HashSet<>(getDefaultToolNames());
        Set<String> exempt = new HashSet<>();

        for (AiHubToolApprovalRule aiHubToolApprovalRule : aiHubToolApprovalRuleRepository
            .findAllByWorkspaceId(workspaceId)) {
            if (aiHubToolApprovalRule.getMode() == AiHubToolApprovalRule.Mode.REQUIRE) {
                required.add(aiHubToolApprovalRule.getToolName());
            } else if (isExemptible(aiHubToolApprovalRule.getToolName())) {
                exempt.add(aiHubToolApprovalRule.getToolName());
            }
        }

        return new Decision(required, exempt);
    }

    public @Nullable ToolArgumentCheck getArgumentCheck(String toolName) {
        Map<String, ToolArgumentCheck> toolArgumentChecks = argumentChecks;

        if (toolArgumentChecks == null) {
            toolArgumentChecks = getContributedArgumentChecks();

            argumentChecks = toolArgumentChecks;
        }

        return toolArgumentChecks.get(toolName);
    }

    public boolean isExemptible(String toolName) {
        Set<String> toolNames = getNotExemptibleToolNames();

        return !toolNames.contains(toolName);
    }

    public boolean isGatedByDefault(String toolName) {
        Set<String> toolNames = getDefaultToolNames();

        return toolNames.contains(toolName) || ToolApprovalDefaults.isGatedByPrefix(toolName);
    }

    private Set<String> getDefaultToolNames() {
        Set<String> toolNames = defaultToolNames;

        if (toolNames == null) {
            toolNames = getContributedToolNames(ContributedToolCallback::approvalRequired);

            defaultToolNames = toolNames;
        }

        return toolNames;
    }

    private Map<String, ToolArgumentCheck> getContributedArgumentChecks() {
        Map<String, ToolArgumentCheck> toolArgumentChecks = new HashMap<>();

        getContributedToolCallbacks().forEach(contributedToolCallback -> {
            ToolArgumentCheck toolArgumentCheck = contributedToolCallback.argumentCheck();

            if (toolArgumentCheck != null) {
                toolArgumentChecks.put(contributedToolCallback.name(), toolArgumentCheck);
            }
        });

        return Map.copyOf(toolArgumentChecks);
    }

    private Stream<ContributedToolCallback> getContributedToolCallbacks() {
        return agentToolCallbackContributorProvider.orderedStream()
            .flatMap(agentToolCallbackContributor -> Stream
                .of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK)
                .flatMap(scope -> agentToolCallbackContributor.getToolCallbacks(scope)
                    .stream()));
    }

    private Set<String> getContributedToolNames(Predicate<ContributedToolCallback> predicate) {
        return getContributedToolCallbacks()
            .filter(predicate)
            .map(ContributedToolCallback::name)
            .collect(Collectors.toUnmodifiableSet());
    }

    private Set<String> getNotExemptibleToolNames() {
        Set<String> toolNames = notExemptibleToolNames;

        if (toolNames == null) {
            toolNames = getContributedToolNames(
                contributedToolCallback -> !contributedToolCallback.approvalExemptible());

            notExemptibleToolNames = toolNames;
        }

        return toolNames;
    }

    public record Decision(Set<String> required, Set<String> exempt) {

        public Decision {
            required = Set.copyOf(required);
            exempt = Set.copyOf(exempt);
        }

        public boolean isGated(String toolName) {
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
