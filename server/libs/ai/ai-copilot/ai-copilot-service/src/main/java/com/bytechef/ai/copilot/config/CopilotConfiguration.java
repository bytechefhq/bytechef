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

package com.bytechef.ai.copilot.config;

import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.advisor.EnvironmentAwareQuestionAnswerAdvisor;
import com.bytechef.ai.copilot.advisor.PassThroughAdvisor;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.util.SourceRegistry;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Marko Kriskovic
 */
@Configuration
@ConditionalOnCopilot
public class CopilotConfiguration {

    @Bean
    Advisor questionAnswerAdvisor(
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider,
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider) {

        VectorStore copilotPgVectorStore = copilotPgVectorStoreProvider.getIfAvailable();
        EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
            embeddingProviderStatusProviderProvider.getIfAvailable();

        if (copilotPgVectorStore == null || embeddingProviderStatusProvider == null) {
            return new PassThroughAdvisor();
        }

        return new EnvironmentAwareQuestionAnswerAdvisor(
            copilotPgVectorStore, embeddingProviderStatusProvider, AgentStateConstants.STATE_ENVIRONMENT_ID);
    }

    @Bean
    SourceRegistry copilotSourceRegistry() {
        return SourceRegistry.load();
    }
}
