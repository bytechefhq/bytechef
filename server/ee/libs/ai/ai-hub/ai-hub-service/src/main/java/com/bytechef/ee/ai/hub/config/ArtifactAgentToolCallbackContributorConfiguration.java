/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.ai.hub.artifact.CreateChartToolCallback;
import com.bytechef.ee.ai.hub.artifact.CreatePresentationToolCallback;
import com.bytechef.ee.ai.hub.artifact.CreateWordDocumentToolCallback;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnAiHub
public class ArtifactAgentToolCallbackContributorConfiguration {

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "createChart", "createPresentation", "createWordDocument");

    @Bean
    public AgentToolCallbackContributor artifactAgentToolCallbackContributor(
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider,
        ObjectProvider<ToolArtifactRecorder> toolArtifactRecorderProvider) {

        return scope -> {
            AssetFileFacade assetFileFacade = assetFileFacadeProvider.getIfAvailable();

            if (scope != AgentToolScope.AI_HUB || assetFileFacade == null) {
                return List.of();
            }

            ToolArtifactRecorder toolArtifactRecorder = toolArtifactRecorderProvider.getIfAvailable();

            List<ToolCallback> toolCallbacks = List.of(
                new CreateChartToolCallback(assetFileFacade, toolArtifactRecorder),
                new CreatePresentationToolCallback(assetFileFacade, toolArtifactRecorder),
                new CreateWordDocumentToolCallback(assetFileFacade, toolArtifactRecorder));

            return ContributedToolCallback.of(toolCallbacks, PINNED_TOOL_NAMES, Set.of());
        };
    }
}
