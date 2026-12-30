/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ArtifactAgentToolCallbackContributorConfigurationTest {

    @Test
    void testBuildGetsThePinnedToolsWithoutApproval() {
        AgentToolCallbackContributor contributor = contributor(
            Map.of("assetFileFacade", mock(AssetFileFacade.class)));

        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB))
            .extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrder("createChart", "createPresentation", "createWordDocument");
        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB)).allSatisfy(contributedToolCallback -> {
            assertThat(contributedToolCallback.pinned()).isTrue();
            assertThat(contributedToolCallback.approvalRequired()).isFalse();
            assertThat(ToolApprovalDefaults.isGatedByPrefix(contributedToolCallback.name())).isFalse();
        });
    }

    @ParameterizedTest
    @EnumSource(value = AgentToolScope.class, mode = EnumSource.Mode.EXCLUDE, names = "AI_HUB")
    void testOtherScopesGetNothing(AgentToolScope agentToolScope) {
        AgentToolCallbackContributor contributor = contributor(
            Map.of("assetFileFacade", mock(AssetFileFacade.class)));

        assertThat(contributor.getToolCallbacks(agentToolScope)).isEmpty();
    }

    @Test
    void testNothingIsContributedWithoutAssetFiles() {
        AgentToolCallbackContributor contributor = contributor(Map.of());

        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
    }

    private static AgentToolCallbackContributor contributor(Map<String, Object> beans) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(beans);

        return new ArtifactAgentToolCallbackContributorConfiguration().artifactAgentToolCallbackContributor(
            beanFactory.getBeanProvider(AssetFileFacade.class),
            beanFactory.getBeanProvider(ToolArtifactRecorder.class));
    }
}
