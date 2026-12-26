/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.assetfile.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.automation.assetfile.tool.AssetFileToolCallbacksFactory;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class AssetFileAgentToolCallbackContributorConfigurationTest {

    private static final Set<String> EXPECTED_READ_NAMES = Set.of("listAssetFiles", "getAssetFileContent");

    private static final Set<String> EXPECTED_WRITE_NAMES = Set.of(
        "listAssetFiles", "getAssetFileContent", "createAssetFile", "createBinaryAssetFile",
        "updateAssetFileContent", "cloneAssetFile", "createAssetFileFromUrl");

    @Test
    void testReadModeReturnsExactlyTheTwoReadNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB_ASK);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_READ_NAMES);
    }

    @Test
    void testWriteModeReturnsExactlyTheSevenNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_WRITE_NAMES);
    }

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AssetFileToolCallbacksFactory> present() {
        AssetFileToolCallbacksFactory factory = new AssetFileToolCallbacksFactory(
            mock(AssetFileFacade.class), null,
            new StaticListableBeanFactory().getBeanProvider(AssetFileToolChangeGuard.class));

        ObjectProvider<AssetFileToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(factory);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AssetFileToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static List<ToolCallback>
        toolCallbacks(ObjectProvider<AssetFileToolCallbacksFactory> provider, AgentToolScope scope) {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new AssetFileAgentToolCallbackContributorConfiguration().assetFileAgentToolCallbackContributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }
}
