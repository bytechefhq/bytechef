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

package com.bytechef.component.ai.chat.memory.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.chat.memory.util.VectorStoreChatMemoryUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.VectorStoreFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.vectorstore.VectorStore;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class VectorStoreChatMemoryTest {

    private final ActionContext actionContext = mock(ActionContext.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final VectorStoreFunction vectorStoreFunction = mock(VectorStoreFunction.class);

    @Test
    void testTheContextReachesAVectorStoreWithoutAConnection() throws Exception {
        VectorStore vectorStore = mock(VectorStore.class);

        when(clusterElementDefinitionService.<VectorStoreFunction>getClusterElement("knowledgeBase", 1, "vectorStore"))
            .thenReturn(vectorStoreFunction);
        when(vectorStoreFunction.apply(any(), any(), any(), any(), same(actionContext))).thenReturn(vectorStore);

        Map<String, Object> vectorStoreElement = Map.of(
            "name", "knowledgeBase_1", "type", "knowledgeBase/v1/vectorStore", "parameters", Map.of());
        Map<String, Object> extensions = Map.of("clusterElements", Map.of("vectorStore", vectorStoreElement));

        ChatMemoryFunction chatMemoryFunction = VectorStoreChatMemory.of(clusterElementDefinitionService)
            .getElement();

        ChatMemoryFunction.Result result = chatMemoryFunction.apply(
            ParametersFactory.create(Map.of()), ParametersFactory.create(Map.of()),
            ParametersFactory.create(extensions), Map.of(), actionContext);

        assertThat(result.advisor()).extracting("vectorStore")
            .isSameAs(vectorStore);

        VectorStore resolvedVectorStore = VectorStoreChatMemoryUtils.getVectorStore(
            ParametersFactory.create(extensions), Map.of(), clusterElementDefinitionService, actionContext);

        assertThat(resolvedVectorStore).isSameAs(vectorStore);
    }
}
