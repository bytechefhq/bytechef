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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.platform.ai.tool.SearchDocsTools;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.constant.PlatformType;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class SearchDocsMcpContributorConfiguration {

    @Bean
    McpServerToolCallbackContributor searchDocsMcpContributor(
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
                    embeddingProviderStatusProviderProvider.getIfAvailable();
                VectorStore copilotPgVectorStore = copilotPgVectorStoreProvider.getIfAvailable();

                if (embeddingProviderStatusProvider == null || copilotPgVectorStore == null) {
                    return List.of();
                }

                ToolCallback[] toolCallbacks = ToolCallbacks.from(
                    new SearchDocsTools(embeddingProviderStatusProvider, copilotPgVectorStore));

                return Arrays.stream(toolCallbacks)
                    .<ToolCallback>map(EnvironmentScopedToolCallback::new)
                    .toList();
            }
        };
    }
}
