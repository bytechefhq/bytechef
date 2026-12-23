/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ee.automation.app.tool.ByteChefAppReadTools;
import com.bytechef.ee.automation.app.tool.ByteChefAppToolArgumentChecks;
import com.bytechef.ee.automation.app.tool.ByteChefAppTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class ByteChefAppAgentToolCallbackContributorConfiguration {

    private static final Set<String> APPROVAL_REQUIRED_TOOL_NAMES = Set.of(
        "createByteChefApp", "publishProjectWithApps", "requestByteChefAppChange", "updateByteChefAppPlan");

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "createByteChefApp", "getByteChefApp", "listByteChefApps", "requestByteChefAppChange",
        "reviewByteChefAppPlan");

    @Bean
    public AgentToolCallbackContributor byteChefAppAgentToolCallbackContributor(
        ObjectProvider<ByteChefAppReadTools> byteChefAppReadToolsProvider,
        ObjectProvider<ByteChefAppTools> byteChefAppToolsProvider) {

        return scope -> {
            ByteChefAppReadTools byteChefAppReadTools = byteChefAppReadToolsProvider.getIfAvailable();
            ByteChefAppTools byteChefAppTools = byteChefAppToolsProvider.getIfAvailable();

            if (byteChefAppReadTools == null || byteChefAppTools == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> getBuildToolCallbacks(byteChefAppReadTools, byteChefAppTools);
                case AI_HUB_ASK -> ContributedToolCallback.of(List.of(ToolCallbacks.from(byteChefAppReadTools)));
                default -> List.of();
            };
        };
    }

    private static List<ContributedToolCallback> getBuildToolCallbacks(
        ByteChefAppReadTools byteChefAppReadTools, ByteChefAppTools byteChefAppTools) {

        List<ContributedToolCallback> contributedToolCallbacks = ContributedToolCallback.of(
            List.of(ToolCallbacks.from(byteChefAppReadTools, byteChefAppTools)), PINNED_TOOL_NAMES,
            APPROVAL_REQUIRED_TOOL_NAMES);

        Map<String, ToolArgumentCheck> argumentChecks = ByteChefAppToolArgumentChecks.getArgumentChecks(
            byteChefAppTools::findPublishProblem);

        return contributedToolCallbacks.stream()
            .map(
                contributedToolCallback -> contributedToolCallback.withApprovalNotExemptible(
                    APPROVAL_REQUIRED_TOOL_NAMES))
            .map(
                contributedToolCallback -> contributedToolCallback.withArgumentCheck(argumentChecks))
            .toList();
    }
}
