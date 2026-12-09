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

package com.bytechef.automation.ai.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SearchDocsMcpContributorConfigurationTest {

    private final EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
        mock(EmbeddingProviderStatusProvider.class);
    private final VectorStore copilotPgVectorStore = mock(VectorStore.class);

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
        assertThat(toolCallbacks).allMatch(toolCallback -> toolCallback instanceof EnvironmentScopedToolCallback);
    }

    @Test
    void testMcpContributorOffersNothingWithoutAnEmbeddingStatus() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new SearchDocsMcpContributorConfiguration().searchDocsMcpContributor(
                unavailableProvider(), availableProvider(copilotPgVectorStore));

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    @Test
    void testSearchDocsChecksTheEmbeddingOfTheRequestedEnvironment() {
        ToolCallback searchDocsToolCallback = searchDocsToolCallback();

        String result = searchDocsToolCallback.call("{\"query\":\"webhooks\",\"environment\":\"STAGING\"}");

        assertThat(result).contains("Documentation search is unavailable");

        verify(embeddingProviderStatusProvider).isEmbeddingActive(Environment.STAGING.ordinal());
        verifyNoMoreInteractions(embeddingProviderStatusProvider);
        verifyNoInteractions(copilotPgVectorStore);
    }

    @Test
    void testSearchDocsAsksForTheEnvironmentWhenNothingFixesIt() {
        ToolCallback searchDocsToolCallback = searchDocsToolCallback();

        String result = searchDocsToolCallback.call("{\"query\":\"webhooks\"}");

        assertThat(result).contains("environment is required - ask the user");

        verifyNoInteractions(embeddingProviderStatusProvider, copilotPgVectorStore);
    }

    private ToolCallback searchDocsToolCallback() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new SearchDocsMcpContributorConfiguration().searchDocsMcpContributor(
                availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore));

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        return toolCallbacks.getFirst();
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
