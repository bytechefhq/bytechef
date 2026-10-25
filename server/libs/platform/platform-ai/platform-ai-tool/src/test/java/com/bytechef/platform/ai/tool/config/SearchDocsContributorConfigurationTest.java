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

package com.bytechef.platform.ai.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class SearchDocsContributorConfigurationTest {

    private final EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
        mock(EmbeddingProviderStatusProvider.class);
    private final VectorStore copilotPgVectorStore = mock(VectorStore.class);

    @Test
    void testAgentContributorOffersAnUnpinnedSearchDocsToTheAiHubOnly() {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new SearchDocsAgentToolCallbackContributorConfiguration().searchDocsAgentToolCallbackContributor(
                availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore));

        for (AgentToolScope scope : List.of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK)) {
            assertThat(agentToolCallbackContributor.getToolCallbacks(scope))
                .singleElement()
                .satisfies(contributedToolCallback -> {
                    assertThat(contributedToolCallback.name()).isEqualTo("searchDocs");
                    assertThat(contributedToolCallback.pinned()).isFalse();
                    assertThat(contributedToolCallback.approvalRequired()).isFalse();
                });
        }

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
    }

    @Test
    void testAgentContributorOffersNothingWithoutTheDocsIndex() {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new SearchDocsAgentToolCallbackContributorConfiguration().searchDocsAgentToolCallbackContributor(
                availableProvider(embeddingProviderStatusProvider), unavailableProvider());

        List<ContributedToolCallback> contributedToolCallbacks =
            agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB);

        assertThat(contributedToolCallbacks).isEmpty();
    }

    @Test
    void testMcpContributorOffersSearchDocs() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new SearchDocsMcpContributorConfiguration().searchDocsMcpContributor(
                availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore));

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("searchDocs");
    }

    @Test
    void testMcpContributorOffersNothingWithoutAnEmbeddingStatus() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new SearchDocsMcpContributorConfiguration().searchDocsMcpContributor(
                unavailableProvider(), availableProvider(copilotPgVectorStore));

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> availableProvider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(bean);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> unavailableProvider() {
        return mock(ObjectProvider.class);
    }
}
