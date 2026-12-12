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

package com.bytechef.component.ai.rag.modular.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.RagFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.DocumentJoinerFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.DocumentPostProcessorFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.DocumentRetrieverFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.QueryAugmenterFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.QueryExpanderFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.QueryTransformerFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import org.springframework.ai.rag.retrieval.join.ConcatenationDocumentJoiner;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ModularRagTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);

    @Test
    void testApplyAddsDocumentPostProcessorsInOrder() throws Exception {
        List<String> appliedDocumentPostProcessors = new ArrayList<>();

        DocumentPostProcessor filter = (query, documents) -> {
            appliedDocumentPostProcessors.add("filter");

            return documents;
        };
        DocumentPostProcessor reranker = (query, documents) -> {
            appliedDocumentPostProcessors.add("reranker");

            return documents;
        };

        DocumentRetrieverFunction documentRetrieverFunction =
            (inputParameters, connectionParameters, extensions, componentConnections) -> query -> List.of();

        when(clusterElementDefinitionService.getClusterElement(eq("vectorStore"), eq(1), eq("retriever")))
            .thenReturn(documentRetrieverFunction);
        when(clusterElementDefinitionService.getClusterElement(eq("typesafe"), eq(1), eq("jevDocumentFilter")))
            .thenReturn((DocumentPostProcessorFunction) (inputParameters, connectionParameters) -> filter);
        when(clusterElementDefinitionService.getClusterElement(eq("typesafe"), eq(1), eq("jevDocumentReranker")))
            .thenReturn((DocumentPostProcessorFunction) (inputParameters, connectionParameters) -> reranker);

        Map<String, Object> extensions = Map.of(
            "clusterElements", Map.of(
                "documentRetriever", element("retriever_1", "vectorStore/v1/retriever"),
                "documentPostProcessor", List.of(
                    element("jevDocumentFilter_1", "typesafe/v1/jevDocumentFilter"),
                    element("jevDocumentReranker_1", "typesafe/v1/jevDocumentReranker"))));

        ModularRag modularRag = new ModularRag(clusterElementDefinitionService);

        RetrievalAugmentationAdvisor retrievalAugmentationAdvisor = modularRag.apply(
            ParametersFactory.create(Map.of()), null, ParametersFactory.create(extensions), Map.of(), null);

        ChatClientRequest chatClientRequest = ChatClientRequest.builder()
            .prompt(new Prompt("Where did Milton make landfall?"))
            .build();

        retrievalAugmentationAdvisor.before(chatClientRequest, null);

        assertEquals(List.of("filter", "reranker"), appliedDocumentPostProcessors);
    }

    @Test
    void testTheContextReachesTheDocumentRetriever() throws Exception {
        ActionContext actionContext = mock(ActionContext.class);
        DocumentRetrieverFunction documentRetrieverFunction = mock(DocumentRetrieverFunction.class);

        when(documentRetrieverFunction.apply(any(), any(), any(), any(), same(actionContext)))
            .thenReturn(query -> List.of());
        when(clusterElementDefinitionService.getClusterElement(eq("vectorStore"), eq(1), eq("retriever")))
            .thenReturn(documentRetrieverFunction);

        Map<String, Object> extensions = Map.of(
            "clusterElements", Map.of("documentRetriever", element("retriever_1", "vectorStore/v1/retriever")));

        ModularRag modularRag = new ModularRag(clusterElementDefinitionService);

        RagFunction ragFunction = modularRag.clusterElementDefinition.getElement();

        ragFunction.apply(
            ParametersFactory.create(Map.of()), ParametersFactory.create(Map.of()),
            ParametersFactory.create(extensions), Map.of(), actionContext);

        verify(documentRetrieverFunction).apply(any(), any(), any(), any(), same(actionContext));
    }

    @Test
    void testApplyPassesEmptyConnectionParametersToElementsWithoutConnection() throws Exception {
        List<String> slotsWithEmptyConnectionParameters = new ArrayList<>();

        when(clusterElementDefinitionService.getClusterElement(eq("vectorStore"), eq(1), eq("retriever")))
            .thenReturn((DocumentRetrieverFunction) (
                inputParameters, connectionParameters, extensions,
                componentConnections) -> {

                addIfEmpty(slotsWithEmptyConnectionParameters, "documentRetriever", connectionParameters);

                return query -> List.of();
            });
        when(clusterElementDefinitionService.getClusterElement(eq("rag"), eq(1), eq("rewriteQueryTransformer")))
            .thenReturn((QueryTransformerFunction) (
                inputParameters, connectionParameters, extensions,
                componentConnections) -> {

                addIfEmpty(slotsWithEmptyConnectionParameters, "queryTransformer", connectionParameters);

                return query -> query;
            });
        when(clusterElementDefinitionService.getClusterElement(eq("rag"), eq(1), eq("multiQueryExpander")))
            .thenReturn((QueryExpanderFunction) (
                inputParameters, connectionParameters, extensions,
                componentConnections) -> {

                addIfEmpty(slotsWithEmptyConnectionParameters, "queryExpander", connectionParameters);

                return query -> List.of(query);
            });
        when(clusterElementDefinitionService.getClusterElement(eq("rag"), eq(1), eq("concatenationDocumentJoiner")))
            .thenReturn((DocumentJoinerFunction) (inputParameters, connectionParameters) -> {
                addIfEmpty(slotsWithEmptyConnectionParameters, "documentJoiner", connectionParameters);

                return new ConcatenationDocumentJoiner();
            });
        when(clusterElementDefinitionService.getClusterElement(eq("rag"), eq(1), eq("contextualQueryAugmenter")))
            .thenReturn((QueryAugmenterFunction) (inputParameters, connectionParameters) -> {
                addIfEmpty(slotsWithEmptyConnectionParameters, "queryAugmenter", connectionParameters);

                return ContextualQueryAugmenter.builder()
                    .allowEmptyContext(true)
                    .build();
            });
        when(clusterElementDefinitionService.getClusterElement(eq("typesafe"), eq(1), eq("jevDocumentFilter")))
            .thenReturn((DocumentPostProcessorFunction) (inputParameters, connectionParameters) -> {
                addIfEmpty(slotsWithEmptyConnectionParameters, "documentPostProcessor", connectionParameters);

                return (query, documents) -> documents;
            });

        Map<String, Object> extensions = Map.of(
            "clusterElements", Map.of(
                "queryTransformer", List.of(element("queryTransformer_1", "rag/v1/rewriteQueryTransformer")),
                "queryExpander", element("queryExpander_1", "rag/v1/multiQueryExpander"),
                "documentRetriever", element("retriever_1", "vectorStore/v1/retriever"),
                "documentJoiner", element("documentJoiner_1", "rag/v1/concatenationDocumentJoiner"),
                "documentPostProcessor", List.of(element("jevDocumentFilter_1", "typesafe/v1/jevDocumentFilter")),
                "queryAugmenter", element("queryAugmenter_1", "rag/v1/contextualQueryAugmenter")));

        ModularRag modularRag = new ModularRag(clusterElementDefinitionService);

        modularRag.apply(
            ParametersFactory.create(Map.of()), null, ParametersFactory.create(extensions), Map.of(), null);

        assertEquals(
            List.of(
                "queryTransformer", "queryExpander", "documentRetriever", "documentJoiner", "documentPostProcessor",
                "queryAugmenter"),
            slotsWithEmptyConnectionParameters);
    }

    private static void addIfEmpty(List<String> slots, String slot, Parameters connectionParameters) {
        if (connectionParameters.isEmpty()) {
            slots.add(slot);
        }
    }

    private static Map<String, Object> element(String name, String type) {
        return Map.of("name", name, "type", type, "parameters", Map.of());
    }
}
