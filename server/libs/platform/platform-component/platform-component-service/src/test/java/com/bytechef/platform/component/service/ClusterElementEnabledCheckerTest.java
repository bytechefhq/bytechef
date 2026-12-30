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

package com.bytechef.platform.component.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.definition.ClusterRootComponentDefinition;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementEnabledCheckerTest {

    private final ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

    @Test
    void testCheckClusterElementsEnabledNamesTheDisabledComponentAndItsPlace() {
        mockRoot("aiAgent", clusterElementType("MODEL", "model", "Model"));

        assertThatThrownBy(
            () -> check(disabledComponents("openAi"), Map.of("model", element("openAi_1", "openAi/v1/model"))))
                .isInstanceOf(ComponentDisabledException.class)
                .hasMessage(
                    "The Model element 'openAi_1' of this step uses the component 'openAi', which is disabled by an " +
                        "administrator.");
    }

    @Test
    void testCheckClusterElementsEnabledNamesTheDisabledActionOfAnElement() {
        mockRoot("aiAgent", clusterElementType("PROCESSOR", "processor", "Processor"));

        assertThatThrownBy(
            () -> check(
                disabledActions("script/python"), Map.of("processor", element("script_1", "script/v1/python"))))
                    .isInstanceOf(ComponentDisabledException.class)
                    .hasMessage(
                        "The Processor element 'script_1' of this step uses the action 'python' of the component " +
                            "'script', which is disabled by an administrator.");
    }

    @Test
    void testCheckClusterElementsEnabledNamesTheParentOfANestedElement() {
        mockRoot("aiAgent", clusterElementType("VECTOR_STORE", "vectorStore", "Vector Store"));
        mockRoot("pinecone", clusterElementType("EMBEDDING", "embedding", "Embedding"));

        Map<String, ?> vectorStore = element(
            "pinecone_1", "pinecone/v1/vectorStore",
            Map.of("embedding", element("openAi_2", "openAi/v1/embedding")));

        assertThatThrownBy(() -> check(disabledComponents("openAi"), Map.of("vectorStore", vectorStore)))
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessage(
                "The Embedding element 'openAi_2' of 'pinecone_1' uses the component 'openAi', which is disabled by " +
                    "an administrator.");
    }

    @Test
    void testCheckClusterElementsEnabledChecksEveryElementOfAList() {
        mockRoot("aiAgent", clusterElementType("GUARDRAILS", "guardrails", "Guardrails"));

        List<Map<String, ?>> guardrails = List.of(
            element("guardrails_1", "guardrails/v1/check"), element("presidio_1", "presidio/v1/check"));

        assertThatThrownBy(() -> check(disabledComponents("presidio"), Map.of("guardrails", guardrails)))
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessageContaining("'presidio_1'");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "agents", "chatMemory", "checkForViolations", "dataSource", "destination", "documentJoiner",
            "documentPostProcessor", "documentReader", "documentRetriever", "documentTransformer", "embedding",
            "guardrails", "mcpServers", "model", "other", "probe", "processor", "queryAugmenter", "queryExpander",
            "queryTransformer", "rag", "sanitizeText", "source", "subagent", "test", "vectorStore"
        })
    void testCheckClusterElementsEnabledRefusesADisabledElementOfType(String typeKey) {
        mockRoot("aiAgent", clusterElementType(typeKey, typeKey, typeKey));

        assertThatThrownBy(
            () -> check(disabledComponents("example"), Map.of(typeKey, element("example_1", "example/v1/element"))))
                .isInstanceOf(ComponentDisabledException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "approvalChannels", "tools", "typingIndicators"
    })
    void testCheckClusterElementsEnabledLetsAStepRunWithADisabledElementOfType(String typeKey) {
        mockRoot("aiAgent", clusterElementType(typeKey, typeKey, typeKey));

        Map<String, ?> clusterElement = element(
            "example_1", "example/v1/element", Map.of("model", element("example_2", "example/v1/model")));

        assertThatCode(
            () -> check(disabledComponents("example"), Map.of(typeKey, List.of(clusterElement))))
                .doesNotThrowAnyException();
    }

    @Test
    void testCheckClusterElementsEnabledRefusesAModelBelowAnEnabledTool() {
        mockRoot("aiAgent", clusterElementType("TOOLS", "tools", "Tools"));
        mockRoot("subagent", clusterElementType("MODEL", "model", "Model"));

        Map<String, ?> tool = element(
            "subagent_1", "subagent/v1/run", Map.of("model", element("openAi_1", "openAi/v1/model")));

        assertThatThrownBy(() -> check(disabledComponents("openAi"), Map.of("tools", List.of(tool))))
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessageContaining("The Model element 'openAi_1' of 'subagent_1'");
    }

    @Test
    void testCheckClusterElementsEnabledSkipsElementsBelowAToolWithADisabledAction() {
        mockRoot("aiAgent", clusterElementType("TOOLS", "tools", "Tools"));

        ClusterRootComponentDefinition toolComponentDefinition = mockRoot(
            "subagent", clusterElementType("MODEL", "model", "Model"));

        ClusterElementDefinition<?> clusterElementDefinition = mock(ClusterElementDefinition.class);
        MultipleConnectionsToolFunction toolFunction = mock(MultipleConnectionsToolFunction.class);

        when(toolFunction.actionName()).thenReturn("runAction");
        when(clusterElementDefinition.getName()).thenReturn("run");
        when(clusterElementDefinition.getElement()).thenAnswer(invocation -> toolFunction);
        when(toolComponentDefinition.getClusterElements()).thenReturn(List.of(clusterElementDefinition));

        Map<String, ?> tool = element(
            "subagent_1", "subagent/v1/run", Map.of("model", element("openAi_1", "openAi/v1/model")));

        ComponentVisibilityProvider componentVisibilityProvider = componentVisibilityProvider(
            Set.of("openAi"), Set.of("subagent/runAction"));

        assertThatCode(() -> check(componentVisibilityProvider, Map.of("tools", List.of(tool))))
            .doesNotThrowAnyException();
    }

    @Test
    void testCheckClusterElementsEnabledKeepsADisabledToolBelowAGate() {
        mockRoot("aiAgent", clusterElementType("TOOLS", "tools", "Tools"));
        mockRoot("aiAgentUtils", clusterElementType("TOOLS", "tools", "Tools"));

        Map<String, ?> gate = element(
            "gate_1", "aiAgentUtils/v1/approvalToolGate",
            Map.of("tools", List.of(element("slack_1", "slack/v1/sendMessage"))));

        assertThatCode(() -> check(disabledComponents("slack"), Map.of("tools", List.of(gate))))
            .doesNotThrowAnyException();
    }

    @Test
    void testCheckClusterElementsEnabledIgnoresAnElementTheActionDoesNotTake() {
        ClusterRootComponentDefinition componentDefinition = mockRoot(
            "aiAgent", clusterElementType("DOCUMENT_READER", "documentReader", "Document Reader"),
            clusterElementType("EMBEDDING", "embedding", "Embedding"));

        when(componentDefinition.getActionClusterElementTypes()).thenReturn(Map.of("chat", List.of("EMBEDDING")));

        assertThatCode(
            () -> check(
                disabledComponents("pdf"), Map.of("documentReader", element("pdf_1", "pdf/v1/documentReader"))))
                    .doesNotThrowAnyException();
    }

    @Test
    void testCheckClusterElementsEnabledIgnoresAnElementItsParentElementDoesNotTake() {
        mockRoot("aiAgent", clusterElementType("RAG", "rag", "RAG"));

        ClusterRootComponentDefinition componentDefinition = mockRoot(
            "rag", clusterElementType("QUERY_EXPANDER", "queryExpander", "Query Expander"),
            clusterElementType("VECTOR_STORE", "vectorStore", "Vector Store"));

        when(componentDefinition.getClusterElementClusterElementTypes()).thenReturn(
            Map.of("simple", List.of("vectorStore")));

        Map<String, ?> rag = element(
            "rag_1", "rag/v1/simple", Map.of("queryExpander", element("openAi_1", "openAi/v1/queryExpander")));

        assertThatCode(() -> check(disabledComponents("openAi"), Map.of("rag", rag))).doesNotThrowAnyException();
    }

    @Test
    void testCheckClusterElementsEnabledChecksEveryElementWhenTheComponentDeclaresNoTypes() {
        when(componentDefinitionRegistry.fetchComponentDefinition("aiAgent", 1)).thenReturn(
            Optional.of(mock(ComponentDefinition.class)));

        assertThatThrownBy(
            () -> check(disabledComponents("openAi"), Map.of("model", element("openAi_1", "openAi/v1/model"))))
                .isInstanceOf(ComponentDisabledException.class)
                .hasMessageContaining("'openAi_1' of this step");
    }

    @Test
    void testCheckClusterElementsEnabledChecksEveryElementWhenAParentElementDeclaresNoTypes() {
        mockRoot("aiAgent", clusterElementType("RAG", "rag", "RAG"));

        when(componentDefinitionRegistry.fetchComponentDefinition("rag", 1)).thenReturn(
            Optional.of(mock(ComponentDefinition.class)));

        Map<String, ?> rag = element(
            "rag_1", "rag/v1/simple", Map.of("model", element("openAi_1", "openAi/v1/model")));

        assertThatThrownBy(() -> check(disabledComponents("openAi"), Map.of("rag", rag)))
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessageContaining("'openAi_1' of 'rag_1'");
    }

    @Test
    void testCheckClusterElementsEnabledLoadsNoDefinitionOfAnElementWithoutElements() {
        mockRoot("aiAgent", clusterElementType("MODEL", "model", "Model"));

        check(disabledComponents("pinecone"), Map.of("model", element("openAi_1", "openAi/v1/model")));

        verify(componentDefinitionRegistry, never()).fetchComponentDefinition("openAi", 1);
    }

    @Test
    void testCheckClusterElementsEnabledChecksEveryElementWhenTheComponentIsUnknown() {
        when(componentDefinitionRegistry.fetchComponentDefinition(anyString(), anyInt())).thenReturn(Optional.empty());

        assertThatThrownBy(
            () -> check(disabledComponents("openAi"), Map.of("model", element("openAi_1", "openAi/v1/model"))))
                .isInstanceOf(ComponentDisabledException.class)
                .hasMessageContaining("The model element 'openAi_1' of this step");
    }

    @Test
    void testCheckClusterElementsEnabledReturnsAtOnceWithoutAPolicyProvider() {
        ClusterElementEnabledChecker clusterElementEnabledChecker = new ClusterElementEnabledChecker(
            componentDefinitionRegistry, List.of());

        clusterElementEnabledChecker.checkClusterElementsEnabled(
            "aiAgent", 1, "chat", Map.of("clusterElements", "not a map"));

        verifyNoInteractions(componentDefinitionRegistry);
    }

    @Test
    void testCheckClusterElementsEnabledReturnsAtOnceWithoutClusterElements() {
        ComponentVisibilityProvider componentVisibilityProvider = mock(ComponentVisibilityProvider.class);

        ClusterElementEnabledChecker clusterElementEnabledChecker = new ClusterElementEnabledChecker(
            componentDefinitionRegistry, List.of(componentVisibilityProvider));

        clusterElementEnabledChecker.checkClusterElementsEnabled("aiAgent", 1, "chat", null);
        clusterElementEnabledChecker.checkClusterElementsEnabled("aiAgent", 1, "chat", Map.of());
        clusterElementEnabledChecker.checkClusterElementsEnabled("aiAgent", 1, "chat", Map.of("other", "value"));

        verifyNoInteractions(componentDefinitionRegistry, componentVisibilityProvider);
    }

    @Test
    void testCheckClusterElementsEnabledStopsTheStepWhenThePolicyCannotBeRead() {
        mockRoot("aiAgent", clusterElementType("MODEL", "model", "Model"));

        ComponentVisibilityProvider componentVisibilityProvider = mock(ComponentVisibilityProvider.class);

        when(componentVisibilityProvider.isVisible(any())).thenThrow(new IllegalStateException("db password"));

        assertThatThrownBy(
            () -> check(componentVisibilityProvider, Map.of("model", element("openAi_1", "openAi/v1/model"))))
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage(ClusterElementEnabledChecker.CHECK_FAILED_TEXT)
                .hasNoCause();
    }

    private void check(ComponentVisibilityProvider componentVisibilityProvider, Map<String, ?> clusterElements) {
        ClusterElementEnabledChecker clusterElementEnabledChecker = new ClusterElementEnabledChecker(
            componentDefinitionRegistry, List.of(componentVisibilityProvider));

        clusterElementEnabledChecker.checkClusterElementsEnabled(
            "aiAgent", 1, "chat", Map.of("clusterElements", clusterElements));
    }

    private static ClusterElementType clusterElementType(String name, String key, String label) {
        return new ClusterElementType(name, key, label);
    }

    private static ComponentVisibilityProvider componentVisibilityProvider(
        Set<String> disabledComponentNames, Set<String> disabledActions) {

        return new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return !disabledComponentNames.contains(componentName);
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return !disabledActions.contains(componentName + "/" + actionName);
            }
        };
    }

    private static ComponentVisibilityProvider disabledActions(String... actions) {
        return componentVisibilityProvider(Set.of(), Set.of(actions));
    }

    private static ComponentVisibilityProvider disabledComponents(String... componentNames) {
        return componentVisibilityProvider(Set.of(componentNames), Set.of());
    }

    private static Map<String, ?> element(String name, String type) {
        return Map.of("name", name, "type", type, "parameters", Map.of());
    }

    private static Map<String, ?> element(String name, String type, Map<String, ?> clusterElements) {
        return Map.of("name", name, "type", type, "parameters", Map.of(), "clusterElements", clusterElements);
    }

    private ClusterRootComponentDefinition mockRoot(String name, ClusterElementType... clusterElementTypes) {
        ClusterRootComponentDefinition componentDefinition = mock(ClusterRootComponentDefinition.class);

        when(componentDefinition.getClusterElementTypes()).thenReturn(Arrays.asList(clusterElementTypes));
        when(componentDefinitionRegistry.fetchComponentDefinition(name, 1)).thenReturn(
            Optional.of(componentDefinition));

        return componentDefinition;
    }
}
