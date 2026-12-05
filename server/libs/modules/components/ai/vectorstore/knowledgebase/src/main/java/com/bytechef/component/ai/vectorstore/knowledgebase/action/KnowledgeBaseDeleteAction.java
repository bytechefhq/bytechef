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

package com.bytechef.component.ai.vectorstore.knowledgebase.action;

import static com.bytechef.component.ai.vectorstore.constant.VectorStoreConstants.METADATA_FILTER_PROPERTY;
import static com.bytechef.component.ai.vectorstore.knowledgebase.util.KnowledgeBaseVectorStore.createVectorStore;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.platform.component.definition.VectorStoreComponentDefinition.DELETE;

import com.bytechef.component.ai.vectorstore.VectorStore;
import com.bytechef.component.ai.vectorstore.knowledgebase.util.KnowledgeBaseOptionsUtils;
import com.bytechef.component.ai.vectorstore.knowledgebase.util.KnowledgeBaseResolver;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.util.Map;

/**
 * @author Marko Kriskovic
 */
public final class KnowledgeBaseDeleteAction {

    private KnowledgeBaseDeleteAction() {
    }

    public static ActionDefinition of(
        org.springframework.ai.vectorstore.VectorStore vectorStore, KnowledgeBaseService knowledgeBaseService) {

        VectorStore kbVectorStore = createVectorStore(vectorStore);

        return action(DELETE)
            .title("Delete Documents")
            .description("Delete documents from the knowledge base by metadata filter.")
            .properties(
                KnowledgeBaseOptionsUtils.knowledgeBaseProperty(
                    "The knowledge base to delete documents from.",
                    KnowledgeBaseOptionsUtils.knowledgeBaseActionOptions(knowledgeBaseService)),
                KnowledgeBaseOptionsUtils.legacyKnowledgeBaseIdProperty(),
                METADATA_FILTER_PROPERTY)
            .help("", "https://docs.bytechef.io/reference/components/knowledgeBase_v1#delete-documents")
            .perform((MultipleConnectionsPerformFunction) (
                inputParameters, componentConnections, extensions, context) -> perform(
                    KnowledgeBaseResolver.withResolvedKnowledgeBaseId(
                        inputParameters, KnowledgeBaseResolver.getEnvironmentId(context), knowledgeBaseService),
                    kbVectorStore));
    }

    private static Object perform(Parameters inputParameters, VectorStore vectorStore) {
        vectorStore.delete(inputParameters, ParametersFactory.create(Map.of()), null);

        return null;
    }

}
