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

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ClusterElementDefinition.OptionsFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventListener;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.ai.usage.AiUsageRecordingChatModel;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.aspect.TokenRefreshAspect;
import com.bytechef.platform.component.aspect.TokenRefreshHandler;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProvider;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.datastream.ClusterElementResolverFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.ValueProperty;
import com.bytechef.platform.component.exception.AgentToolOnlyException;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.PlatformType;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class ClusterElementDefinitionServiceTest {

    private static final String COMPONENT_NAME = "testComponent";
    private static final int COMPONENT_VERSION = 1;
    private static final String MCP_TOOLS = "mcpTools";

    @Mock
    private ComponentDefinitionRegistry componentDefinitionRegistry;

    @Mock
    private ContextFactory contextFactory;

    private ClusterElementDefinitionServiceImpl clusterElementDefinitionService;

    @BeforeEach
    void setUp() {
        clusterElementDefinitionService = new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(), mock());
    }

    @Test
    void testGetClusterElementDefinitionWithExactTypeName() {
        String clusterElementName = "openai";
        String clusterElementTypeName = "TOOLS";

        ClusterElementType toolsType = new ClusterElementType("TOOLS", "tools", "Tools");

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            createMatchableClusterElementDefinition(clusterElementName, toolsType);

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ClusterElementDefinition result = clusterElementDefinitionService.getClusterElementDefinition(
            COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, clusterElementTypeName);

        assertNotNull(result);
        assertEquals(COMPONENT_NAME, result.getComponentName());
        assertEquals(COMPONENT_VERSION, result.getComponentVersion());
        assertEquals(clusterElementName, result.getName());
    }

    @Test
    void testGetClusterElementDefinitionWithChatMemoryTypeMatch() {
        String clusterElementName = "openai";
        String clusterElementTypeName = "CHAT_MEMORY";

        ClusterElementType chatMemoryType = new ClusterElementType("CHAT_MEMORY", "chatMemory", "Chat Memory");

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            createMatchableClusterElementDefinition(clusterElementName, chatMemoryType);

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ClusterElementDefinition result = clusterElementDefinitionService.getClusterElementDefinition(
            COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, clusterElementTypeName);

        assertNotNull(result);
        assertEquals(clusterElementName, result.getName());
    }

    @Test
    void testGetClusterElementDefinitionWithVectorStoreTypeMatch() {
        String clusterElementName = "pinecone";
        String clusterElementTypeName = "VECTOR_STORE";

        ClusterElementType vectorStoreType = new ClusterElementType("VECTOR_STORE", "vectorStore", "Vector Store");

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            createMatchableClusterElementDefinition(clusterElementName, vectorStoreType);

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ClusterElementDefinition result = clusterElementDefinitionService.getClusterElementDefinition(
            COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, clusterElementTypeName);

        assertNotNull(result);
        assertEquals(clusterElementName, result.getName());
    }

    @Test
    void testGetClusterElementDefinitionsMatchesTheTypeByNameWhateverItsRequiredFlag() {
        ClusterElementType requiredModelType = new ClusterElementType("MODEL", "model", "Model", true);
        ClusterElementType optionalModelType = new ClusterElementType("MODEL", "model", "Model", false);

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(
            List.of(createMatchableClusterElementDefinition("openai", requiredModelType)));

        when(componentDefinitionRegistry.getComponentDefinitions()).thenReturn(List.of(componentDefinition));

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(optionalModelType);

        assertEquals(1, clusterElementDefinitions.size());
        assertEquals("openai", clusterElementDefinitions.getFirst()
            .getName());
    }

    @Test
    void testGetComponentClusterElementDefinitionsMatchesTheTypeByNameWhateverItsRequiredFlag() {
        ClusterElementType requiredModelType = new ClusterElementType("MODEL", "model", "Model", true);
        ClusterElementType optionalModelType = new ClusterElementType("MODEL", "model", "Model", false);

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(
            List.of(createMatchableClusterElementDefinition("openai", requiredModelType)));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(
                COMPONENT_NAME, COMPONENT_VERSION, optionalModelType);

        assertEquals(1, clusterElementDefinitions.size());
    }

    @Test
    void testGetClusterElementDefinitionsLeavesOutClusterElementsOfAnotherType() {
        ComponentDefinition componentDefinition = createComponentDefinitionWithModelAndChatMemory();

        when(componentDefinitionRegistry.getComponentDefinitions()).thenReturn(List.of(componentDefinition));

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(
                new ClusterElementType("MODEL", "model", "Model"));

        assertEquals(1, clusterElementDefinitions.size());
        assertEquals("openai", clusterElementDefinitions.getFirst()
            .getName());
    }

    @Test
    void testGetClusterElementDefinitionStubsReadsTheIndexStubsWithoutLoadingComponents() {
        ComponentDefinition componentDefinition = createComponentDefinitionWithModelAndChatMemory();

        when(componentDefinitionRegistry.getStaticComponentDefinitions()).thenReturn(List.of(componentDefinition));

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitionStubs(
                new ClusterElementType("MODEL", "model", "Model"));

        assertEquals(1, clusterElementDefinitions.size());
        assertEquals("openai", clusterElementDefinitions.getFirst()
            .getName());
        verify(componentDefinitionRegistry, never()).getComponentDefinitions();
    }

    @Test
    void testGetComponentClusterElementDefinitionsLeavesOutClusterElementsOfAnotherType() {
        ComponentDefinition componentDefinition = createComponentDefinitionWithModelAndChatMemory();

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(
                COMPONENT_NAME, COMPONENT_VERSION, new ClusterElementType("MODEL", "model", "Model"));

        assertEquals(1, clusterElementDefinitions.size());
        assertEquals("openai", clusterElementDefinitions.getFirst()
            .getName());
    }

    @Test
    void testGetClusterElementDefinitionWithNonMatchingTypeThrowsException() {
        String clusterElementName = "openai";
        String clusterElementTypeName = "NONEXISTENT";

        ClusterElementType toolsType = new ClusterElementType("TOOLS", "tools", "Tools");

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            createFilterOnlyClusterElementDefinition(clusterElementName, toolsType);

        ComponentDefinition componentDefinition = createComponentDefinitionForError(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> clusterElementDefinitionService.getClusterElementDefinition(
                COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, clusterElementTypeName));

        assertEquals(
            "Cluster element definition " + clusterElementName + " with type " + clusterElementTypeName +
                " not found in component " + COMPONENT_NAME,
            exception.getMessage());
    }

    @Test
    void testGetClusterElementDefinitionWithNonMatchingNameThrowsException() {
        String clusterElementName = "nonExistentElement";
        String clusterElementTypeName = "TOOLS";

        ClusterElementType toolsType = new ClusterElementType("TOOLS", "tools", "Tools");

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            createFilterOnlyClusterElementDefinition("openai", toolsType);

        ComponentDefinition componentDefinition = createComponentDefinitionForError(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> clusterElementDefinitionService.getClusterElementDefinition(
                COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, clusterElementTypeName));

        assertEquals(
            "Cluster element definition " + clusterElementName + " with type " + clusterElementTypeName +
                " not found in component " + COMPONENT_NAME,
            exception.getMessage());
    }

    @Test
    void testExecuteToolDispatchesMultipleConnectionsToolFunction() throws Exception {
        String clusterElementName = "aiAgent";
        Object expectedResult = new Object();

        MultipleConnectionsToolFunction toolFunction = mock(MultipleConnectionsToolFunction.class);

        when(toolFunction.apply(any(), any(), any(), any(), any())).thenReturn(expectedResult);

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(clusterElementName);
        when(elementDefinition.getElement()).thenAnswer(ignored -> toolFunction);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(elementDefinition));
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ClusterElementContext clusterElementContext = mock(ClusterElementContext.class);

        when(contextFactory.createClusterElementContext(
            eq(COMPONENT_NAME), eq(COMPONENT_VERSION), eq(clusterElementName), isNull(), eq(4L),
            eq(PlatformType.EMBEDDED), anyBoolean()))
                .thenReturn(clusterElementContext);

        Map<String, ?> inputParameters = Map.of("userPrompt", "hi");
        Map<String, ?> extensions = Map.of("ext", "v");
        Map<String, ComponentConnection> componentConnections = Map.of();

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, inputParameters, extensions, componentConnections,
            4L,
            PlatformType.EMBEDDED, true);

        assertSame(expectedResult, result);

        verify(toolFunction).apply(
            any(Parameters.class), any(Parameters.class), any(Parameters.class), eq(componentConnections),
            eq(clusterElementContext));
    }

    @Test
    void testGetClusterElementRecordsTheCallsOfAModel() throws Exception {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));

        ModelFunction modelFunction = (inputParameters, connectionParameters, responseFormatRequired) -> chatModel;

        mockClusterElement(COMPONENT_NAME, "model", modelFunction);

        ModelFunction recordingModelFunction = clusterElementDefinitionService.getClusterElement(
            COMPONENT_NAME, COMPONENT_VERSION, "model");

        ChatModel recordingChatModel = (ChatModel) recordingModelFunction.apply(
            mock(Parameters.class), mock(Parameters.class), false);

        List<AiUsageEvent> aiUsageEvents = collectAiUsageEvents(() -> recordingChatModel.call(new Prompt("hello")));

        assertEquals(1, aiUsageEvents.size());

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertEquals(COMPONENT_NAME, aiUsageEvent.provider());
    }

    @Test
    void testExecuteToolRecordsOnlyTheModelCallsOfATool() throws Exception {
        MultipleConnectionsToolFunction toolFunction = mock(MultipleConnectionsToolFunction.class);

        when(toolFunction.apply(any(), any(), any(), any(), any())).thenReturn("ok");

        mockClusterElement("firecrawl", "scrape", toolFunction);

        MultipleConnectionsToolFunction modelToolFunction = mockModelToolFunction();

        mockClusterElement("aiText", "summarize", modelToolFunction);

        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.AI_HUB)
            .build();

        List<AiUsageEvent> toolAiUsageEvents = collectAiUsageEvents(
            () -> AiUsageContextHolder.runWith(
                aiUsageContext,
                () -> clusterElementDefinitionService.executeTool(
                    "firecrawl", COMPONENT_VERSION, "scrape", Map.of(), Map.of(), Map.of(), null, null, false)));
        List<AiUsageEvent> modelToolAiUsageEvents = collectAiUsageEvents(
            () -> AiUsageContextHolder.runWith(
                aiUsageContext,
                () -> clusterElementDefinitionService.executeTool(
                    "aiText", COMPONENT_VERSION, "summarize", Map.of(), Map.of(), Map.of(), null, null, false)));

        assertEquals(0, toolAiUsageEvents.size());
        assertEquals(1, modelToolAiUsageEvents.size());

        AiUsageEvent aiUsageEvent = modelToolAiUsageEvents.getFirst();

        assertEquals(aiUsageContext.withComponentName("aiText"), aiUsageEvent.context());
    }

    @Test
    void testExecuteToolWithoutAnAiUsageContextTakesItFromTheActionContext() throws Exception {
        MultipleConnectionsToolFunction modelToolFunction = mockModelToolFunction();

        mockClusterElement("aiText", "summarize", modelToolFunction);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getEnvironmentId()).thenReturn(2L);
        when(actionContext.getJobId()).thenReturn(5L);
        when(actionContext.getJobPrincipalId()).thenReturn(4L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.EMBEDDED);
        when(actionContext.getTaskExecutionId()).thenReturn(6L);
        when(actionContext.getWorkflowId()).thenReturn("workflow-1");
        when(actionContext.toClusterElementContext("aiText", COMPONENT_VERSION, "summarize", null))
            .thenReturn(mock(ClusterElementContext.class));

        List<AiUsageEvent> aiUsageEvents = collectAiUsageEvents(
            () -> clusterElementDefinitionService.executeTool(
                "aiText", COMPONENT_VERSION, "summarize", Map.of(), Map.of(), Map.of(), actionContext));

        AiUsageContext expectedAiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .componentName("aiText")
            .environmentId(2L)
            .jobId(5L)
            .jobPrincipalId(4L)
            .platformType(PlatformType.EMBEDDED)
            .taskExecutionId(6L)
            .workflowId("workflow-1")
            .build();

        assertEquals(1, aiUsageEvents.size());

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertEquals(expectedAiUsageContext, aiUsageEvent.context());
    }

    private static MultipleConnectionsToolFunction mockModelToolFunction() throws Exception {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        MultipleConnectionsToolFunction toolFunction = mock(MultipleConnectionsToolFunction.class);

        when(toolFunction.apply(any(), any(), any(), any(), any()))
            .thenAnswer(ignored -> recordingChatModel.call(new Prompt("hello")));

        return toolFunction;
    }

    private void mockClusterElement(String componentName, String clusterElementName, Object element) {
        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(clusterElementName);
        when(elementDefinition.getElement()).thenAnswer(ignored -> element);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(elementDefinition));
        when(componentDefinitionRegistry.getComponentDefinition(componentName, COMPONENT_VERSION))
            .thenReturn(componentDefinition);
    }

    private static List<AiUsageEvent> collectAiUsageEvents(Runnable runnable) {
        List<AiUsageEvent> aiUsageEvents = new ArrayList<>();

        AiUsageEventListener aiUsageEventListener = aiUsageEvents::add;

        AiUsageEventPublisher.addListener(aiUsageEventListener);

        try {
            runnable.run();
        } finally {
            AiUsageEventPublisher.removeListener(aiUsageEventListener);
        }

        return aiUsageEvents;
    }

    @Test
    void testExecuteToolWithAGivenContextUsesItInsteadOfTheFactory() throws Exception {
        String clusterElementName = "aiAgent";
        Object expectedResult = new Object();

        MultipleConnectionsToolFunction toolFunction = mock(MultipleConnectionsToolFunction.class);

        when(toolFunction.apply(any(), any(), any(), any(), any())).thenReturn(expectedResult);

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(clusterElementName);
        when(elementDefinition.getElement()).thenAnswer(ignored -> toolFunction);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(elementDefinition));
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ClusterElementContext parentDerivedContext = mock(ClusterElementContext.class);
        ActionContextAware parentContext = mock(ActionContextAware.class);
        Map<String, ComponentConnection> componentConnections = Map.of();

        when(parentContext.toClusterElementContext(COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, null))
            .thenReturn(parentDerivedContext);

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, clusterElementName, Map.of("userPrompt", "hi"), Map.of(),
            componentConnections, parentContext);

        assertSame(expectedResult, result);

        verify(toolFunction).apply(
            any(Parameters.class), any(Parameters.class), any(Parameters.class), eq(componentConnections),
            eq(parentDerivedContext));
        verifyNoInteractions(contextFactory);
    }

    @Test
    void testExecuteToolGivesAnActionUsedAsAToolTheActionContextOfItsJob() {
        String actionName = "findRecords";

        ComponentDefinition componentDefinition = createComponentDefinitionWithActionTool(actionName);

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ActionContextAware actionContext = mock(ActionContextAware.class);
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);
        ActionContextAware parentContext = mock(ActionContextAware.class);

        when(parentContext.toClusterElementContext(COMPONENT_NAME, COMPONENT_VERSION, actionName, null))
            .thenReturn(clusterElementContext);
        when(clusterElementContext.toActionContext(COMPONENT_NAME, COMPONENT_VERSION, actionName, null))
            .thenReturn(actionContext);

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, actionName, Map.of(), null, parentContext);

        assertSame(actionContext, result);
    }

    @Test
    void testExecuteToolWithSeveralConnectionsGivesAnActionUsedAsAToolTheActionContextOfItsJob() {
        String actionName = "findRecords";

        ComponentDefinition componentDefinition = createComponentDefinitionWithActionTool(actionName);

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        ActionContextAware actionContext = mock(ActionContextAware.class);
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);
        ActionContextAware parentContext = mock(ActionContextAware.class);

        when(parentContext.toClusterElementContext(COMPONENT_NAME, COMPONENT_VERSION, actionName, null))
            .thenReturn(clusterElementContext);
        when(clusterElementContext.toActionContext(COMPONENT_NAME, COMPONENT_VERSION, actionName, null))
            .thenReturn(actionContext);

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, actionName, Map.of(), Map.of(), Map.of(), parentContext);

        assertSame(actionContext, result);
    }

    @Test
    void testToolClusterElementDefinitionGetsTheToolNameAndDescriptionProperties() {
        ClusterElementDefinition result = getToolClusterElementDefinition(List.of());

        assertEquals(List.of("toolName", "toolDescription"), getPropertyNames(result));
    }

    @Test
    void testTheToolNamePlaceholderShowsTheDefaultNameOfThisTool() {
        ClusterElementDefinition result = getToolClusterElementDefinition(List.of());

        ValueProperty<?> toolNameProperty = (ValueProperty<?>) result.getProperties()
            .getFirst();

        assertEquals("Defaults to TESTCOMPONENT_POST", toolNameProperty.getPlaceholder());
    }

    @Test
    void testTheContributedToolPropertiesAreOptional() {
        ClusterElementDefinition result = getToolClusterElementDefinition(List.of());

        List<? extends Property> properties = result.getProperties();

        assertEquals(2, properties.size());

        for (Property property : properties) {
            assertFalse(property.getRequired());
        }
    }

    @Test
    void testTheContributedToolPropertiesArePrependedToTheDeclaredOnes() {
        ClusterElementDefinition result = getToolClusterElementDefinition(List.of(string("url")));

        assertEquals(List.of("toolName", "toolDescription", "url"), getPropertyNames(result));
    }

    @Test
    void testADeclaredToolPropertyIsNotContributedTwice() {
        ClusterElementDefinition result = getToolClusterElementDefinition(
            List.of(string("toolName"), string("url")));

        assertEquals(List.of("toolDescription", "toolName", "url"), getPropertyNames(result));
    }

    @Test
    void testAToolCallbackProviderElementIsNotGivenTheToolProperties() {
        ClusterElementDefinition result = getToolClusterElementDefinition(
            List.of(string("url")), mock(ToolCallbackProviderFunction.class));

        assertEquals(List.of("url"), getPropertyNames(result));
    }

    @Test
    void testAMultipleConnectionsToolCallbackProviderElementIsNotGivenTheToolProperties() {
        ClusterElementDefinition result = getToolClusterElementDefinition(
            List.of(string("url")), mock(MultipleConnectionsToolCallbackProviderFunction.class));

        assertEquals(List.of("url"), getPropertyNames(result));
    }

    @Test
    void testAToolCallbackProviderElementKeepsOnlyTheToolPropertiesItDeclares() {
        ClusterElementDefinition result = getToolClusterElementDefinition(
            List.of(string("toolName"), string("url")), mock(ToolCallbackProviderFunction.class));

        assertEquals(List.of("toolName", "url"), getPropertyNames(result));
    }

    @Test
    void testANonToolClusterElementDefinitionIsNotGivenTheToolProperties() {
        ClusterElementType chatMemoryType = new ClusterElementType("CHAT_MEMORY", "chatMemory", "Chat Memory");

        ClusterElementDefinition result = getClusterElementDefinition(
            chatMemoryType, "CHAT_MEMORY", List.of(string("url")));

        assertEquals(List.of("url"), getPropertyNames(result));
    }

    @Test
    void testExecuteToolClosesTheToolCallbackProviderAfterReadingItsDefinitions() throws Exception {
        ClosableToolCallbackProvider toolCallbackProvider = new ClosableToolCallbackProvider(null);

        mockToolCallbackProviderFunction(toolCallbackProvider);

        clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, null, null, true);

        assertEquals(List.of("definitionsRead", "closed"), toolCallbackProvider.events);
    }

    @Test
    void testExecuteToolListsTheToolDefinitionsOfAToolCallbackProvider() throws Exception {
        ClosableToolCallbackProvider toolCallbackProvider = new ClosableToolCallbackProvider(null);

        mockToolCallbackProviderFunction(toolCallbackProvider);

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, null, null, true);

        assertEquals(
            List.of(Map.of("name", "notion-search", "description", "Searches", "inputSchema", "{}")), result);
    }

    @Test
    void testExecuteToolStillReturnsTheToolDefinitionsWhenClosingTheProviderFails() throws Exception {
        ClosableToolCallbackProvider toolCallbackProvider = new ClosableToolCallbackProvider(
            new IllegalStateException("connection reset"));

        mockToolCallbackProviderFunction(toolCallbackProvider);

        Object result = clusterElementDefinitionService.executeTool(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, null, null, true);

        assertEquals(
            List.of(Map.of("name", "notion-search", "description", "Searches", "inputSchema", "{}")), result);
        assertEquals(List.of("definitionsRead", "closed"), toolCallbackProvider.events);
    }

    @Test
    void testListMcpToolsReturnsTheProviderToolsAndClosesTheProvider() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
        List<McpRemoteTool> mcpRemoteTools = List.of(new McpRemoteTool("notion-search", "Searches", Map.of()));

        when(mcpToolsProvider.listTools()).thenReturn(mcpRemoteTools);

        mockMcpToolsProviderFunction(mcpToolsProvider);

        List<McpRemoteTool> result = clusterElementDefinitionService.listMcpTools(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null);

        assertEquals(mcpRemoteTools, result);

        verify(mcpToolsProvider).close();
    }

    @Test
    void testListMcpToolsClosesTheProviderWhenListingFails() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);

        when(mcpToolsProvider.listTools()).thenThrow(new IllegalStateException("connection reset"));

        mockMcpToolsProviderFunction(mcpToolsProvider);

        assertThrows(
            ExecutionException.class,
            () -> clusterElementDefinitionService.listMcpTools(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null));

        verify(mcpToolsProvider).close();
    }

    @Test
    void testCallMcpToolReturnsTheProviderResultAndClosesTheProvider() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
        Map<String, Object> callToolResult = Map.of("content", List.of(), "isError", true);

        when(mcpToolsProvider.callTool("notion-search", Map.of("query", "roadmap"))).thenReturn(callToolResult);

        mockMcpToolsProviderFunction(mcpToolsProvider);

        Map<String, Object> result = clusterElementDefinitionService.callMcpTool(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, "notion-search", Map.of("query", "roadmap"));

        assertEquals(callToolResult, result);

        verify(mcpToolsProvider).close();
    }

    @Test
    void testCallMcpToolClosesTheProviderWhenTheCallFails() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);

        when(mcpToolsProvider.callTool("notion-search", Map.of())).thenThrow(new ProviderException(500, "boom"));

        mockMcpToolsProviderFunction(mcpToolsProvider);

        assertThrows(
            ProviderException.class,
            () -> clusterElementDefinitionService.callMcpTool(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, "notion-search", Map.of()));

        verify(mcpToolsProvider).close();
    }

    @Test
    void testAFailingCloseDoesNotReplaceTheListedTools() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
        List<McpRemoteTool> mcpRemoteTools = List.of(new McpRemoteTool("notion-search", "Searches", Map.of()));

        when(mcpToolsProvider.listTools()).thenReturn(mcpRemoteTools);
        doThrow(new IllegalStateException("close failed")).when(mcpToolsProvider)
            .close();

        mockMcpToolsProviderFunction(mcpToolsProvider);

        List<McpRemoteTool> result = clusterElementDefinitionService.listMcpTools(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null);

        assertEquals(mcpRemoteTools, result);
    }

    @Test
    void testAFailingCloseDoesNotReplaceTheCallError() throws Exception {
        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
        ProviderException providerException = new ProviderException(500, "boom");

        when(mcpToolsProvider.callTool("notion-search", Map.of())).thenThrow(providerException);
        doThrow(new IllegalStateException("close failed")).when(mcpToolsProvider)
            .close();

        mockMcpToolsProviderFunction(mcpToolsProvider);

        ProviderException thrownException = assertThrows(
            ProviderException.class,
            () -> clusterElementDefinitionService.callMcpTool(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, "notion-search", Map.of()));

        assertSame(providerException, thrownException);
    }

    @Test
    void testListMcpToolsRejectsAnElementThatIsNotAnMcpToolsProvider() {
        mockClusterElement(mock(ToolCallbackProviderFunction.class));

        assertThrows(
            ExecutionException.class,
            () -> clusterElementDefinitionService.listMcpTools(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null));
    }

    @Test
    void testCallMcpToolRejectsAnElementThatIsNotAnMcpToolsProvider() {
        mockClusterElement(mock(ToolFunction.class));

        assertThrows(
            ExecutionException.class,
            () -> clusterElementDefinitionService.callMcpTool(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), null, "notion-search", Map.of()));
    }

    @Test
    void testCallMcpToolRefreshesTheTokenAndRetriesWhenTheRemoteCallIsUnauthorized() throws Exception {
        ComponentConnection componentConnection = new ComponentConnection(
            COMPONENT_NAME, 1, 7L, Map.of("accessToken", "expired"), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);
        ComponentConnection refreshedComponentConnection = new ComponentConnection(
            COMPONENT_NAME, 1, 7L, Map.of("accessToken", "fresh"), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

        McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
        ProviderException unauthorizedException = new ProviderException(401, "Unauthorized");
        Map<String, Object> callToolResult = Map.of("content", List.of());

        when(mcpToolsProvider.callTool("notion-search", Map.of()))
            .thenThrow(unauthorizedException)
            .thenReturn(callToolResult);

        McpToolsProviderFunction mcpToolsProviderFunction = mockMcpToolsProviderFunction(mcpToolsProvider);

        TokenRefreshHandler tokenRefreshHandler = mock(TokenRefreshHandler.class);

        when(tokenRefreshHandler.shouldRefresh(COMPONENT_NAME, componentConnection, unauthorizedException))
            .thenReturn(true);
        when(tokenRefreshHandler.refreshCredentials(eq(componentConnection), any()))
            .thenReturn(refreshedComponentConnection);

        AspectJProxyFactory aspectJProxyFactory = new AspectJProxyFactory(clusterElementDefinitionService);

        aspectJProxyFactory.setProxyTargetClass(true);
        aspectJProxyFactory.addAspect(new TokenRefreshAspect(contextFactory, tokenRefreshHandler));

        ClusterElementDefinitionService proxiedClusterElementDefinitionService = aspectJProxyFactory.getProxy();

        Map<String, Object> result = proxiedClusterElementDefinitionService.callMcpTool(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of(), componentConnection, "notion-search", Map.of());

        assertEquals(callToolResult, result);

        verify(mcpToolsProviderFunction, times(2)).apply(any(Parameters.class), any(Parameters.class), any());
        verify(mcpToolsProvider, times(2)).close();
        verify(contextFactory).createClusterElementContext(
            COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, refreshedComponentConnection, false);
    }

    @Test
    void testExecuteOptionsBuildsTheContextWithTheWorkflowId() throws Exception {
        ClusterElementResolverFunction clusterElementResolver = mock(ClusterElementResolverFunction.class);
        ClusterElementContext clusterElementContext = mock(ClusterElementContext.class);

        when(contextFactory.createClusterElementContext(
            COMPONENT_NAME, COMPONENT_VERSION, "callAiAgent", null, "workflowId", true, clusterElementResolver))
                .thenReturn(clusterElementContext);
        when(componentDefinitionRegistry.getClusterElementProperty(
            eq(COMPONENT_NAME), eq(COMPONENT_VERSION), eq("callAiAgent"), eq("agentUuid"), any(), any(), any(),
            eq(clusterElementContext)))
                .thenAnswer(ignored -> string("agentUuid")
                    .options((OptionsFunction<String>) (
                        inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
                        context) -> List.of(option("Support Agent", "agent-uuid-1"))));

        List<com.bytechef.platform.component.domain.Option> options = clusterElementDefinitionService.executeOptions(
            COMPONENT_NAME, COMPONENT_VERSION, "callAiAgent", "agentUuid", Map.of(), List.of(), null, null,
            "workflowId", clusterElementResolver);

        assertEquals(1, options.size());
        verify(contextFactory).createClusterElementContext(
            COMPONENT_NAME, COMPONENT_VERSION, "callAiAgent", null, "workflowId", true, clusterElementResolver);
    }

    @Test
    void testPropertyHasOptionsDataSourceForAClusterElementPropertyWithDynamicOptions() {
        mockClusterElementWithProperties(
            List.of(
                string("knowledgeBaseId")
                    .options((OptionsFunction<String>) (
                        inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> List.of())
                    .optionsLookupDependsOn("workspace"),
                string("topK")));

        assertTrue(
            clusterElementDefinitionService.propertyHasOptionsDataSource(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore", "knowledgeBaseId"));
        assertFalse(
            clusterElementDefinitionService.propertyHasOptionsDataSource(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore", "topK"));
        assertEquals(
            List.of("workspace"),
            clusterElementDefinitionService.getPropertyLookupDependsOn(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore", "knowledgeBaseId"));
        assertEquals(
            List.of(),
            clusterElementDefinitionService.getPropertyLookupDependsOn(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore", "topK"));
    }

    @Test
    void testPropertyHasOptionsDataSourceIsFalseForAnUnknownComponent() {
        when(componentDefinitionRegistry.hasComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION)).thenReturn(false);

        assertFalse(
            clusterElementDefinitionService.propertyHasOptionsDataSource(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore", "knowledgeBaseId"));
        assertFalse(
            clusterElementDefinitionService.clusterElementDefinesConnection(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore"));
    }

    @Test
    void testClusterElementDefinesConnectionFollowsTheComponentConnection() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinitionRegistry.hasComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION)).thenReturn(true);
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);
        when(componentDefinition.getConnection()).thenReturn(Optional.empty());

        assertFalse(
            clusterElementDefinitionService.clusterElementDefinesConnection(
                COMPONENT_NAME, COMPONENT_VERSION, "vectorStore"));
    }

    @Test
    void testGetClusterElementOfATypeReturnsTheElementOfThatTypeWhenAnotherOneHasTheSameName() {
        Object processor = new Object();
        ClusterElementType processorType = new ClusterElementType("PROCESSOR", "processor", "Processor");
        ToolFunction toolFunction = (inputParameters, connectionParameters, context) -> null;
        ComponentDefinition componentDefinition = component(COMPONENT_NAME)
            .clusterElements(
                ComponentDsl.<ToolFunction>clusterElement("javaScript")
                    .type(ToolFunction.TOOLS)
                    .object(() -> toolFunction),
                ComponentDsl.<Object>clusterElement("javaScript")
                    .type(processorType)
                    .object(() -> processor));

        ApplicationProperties.Component component = new ApplicationProperties.Component();

        component.setRegistry(new ApplicationProperties.Component.Registry());

        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setComponent(component);

        clusterElementDefinitionService = new ClusterElementDefinitionServiceImpl(
            new ComponentDefinitionRegistry(
                applicationProperties, List.of(() -> componentDefinition), List::of, List.of()),
            contextFactory, List.of(), mock());

        Object untypedElement = clusterElementDefinitionService.getClusterElement(
            COMPONENT_NAME, COMPONENT_VERSION, "javaScript");
        Object toolElement = clusterElementDefinitionService.getClusterElement(
            COMPONENT_NAME, COMPONENT_VERSION, "javaScript", ToolFunction.TOOLS);
        Object processorElement = clusterElementDefinitionService.getClusterElement(
            COMPONENT_NAME, COMPONENT_VERSION, "javaScript", processorType);

        assertSame(toolFunction, untypedElement);
        assertSame(toolFunction, toolElement);
        assertSame(processor, processorElement);
    }

    @Test
    void testGetClusterElementDefinitionsOfAComponentReturnsEveryType() {
        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(
            List.of(
                createMatchableClusterElementDefinition(
                    "vectorStore", new ClusterElementType("VECTOR_STORE", "vectorStore", "Vector Store")),
                createMatchableClusterElementDefinition(
                    "search", new ClusterElementType("TOOLS", "tools", "Tools"))));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        List<String> clusterElementNames = clusterElementDefinitionService.getClusterElementDefinitions(
            COMPONENT_NAME, COMPONENT_VERSION)
            .stream()
            .map(ClusterElementDefinition::getName)
            .toList();

        assertEquals(List.of("vectorStore", "search"), clusterElementNames);
    }

    @Test
    void testExecuteToolWithoutAnAgentSaysThatTheToolIsOnlyForAgents() {
        assertExecuteToolIsOnlyForAgents(mock(MultipleConnectionsToolFunction.class));
        assertExecuteToolIsOnlyForAgents(mock(MultipleConnectionsToolCallbackProviderFunction.class));
    }

    @Test
    void testExecuteApprovalChannelCountsAQuestionApartFromAnApproval() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction);

        service.executeApprovalChannel(
            COMPONENT_NAME, COMPONENT_VERSION, "slackApproval",
            Map.of(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION),
            "https://example.com/form", null, mock(ActionContextAware.class, RETURNS_DEEP_STUBS));

        assertEquals(1, counterCount(meterRegistry, "bytechef_question_request"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_approval_request"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_question_delivery_failure"));
    }

    @Test
    void testExecuteApprovalChannelCountsAFailedQuestionDeliveryApartFromAnApproval() throws Exception {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        when(approvalChannelFunction.apply(any(), any(), any(), any())).thenThrow(new IllegalStateException("down"));

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction);

        Map<String, Object> inputParameters = Map.of(
            ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION);

        assertThrows(
            ExecutionException.class,
            () -> service.executeApprovalChannel(
                COMPONENT_NAME, COMPONENT_VERSION, "slackApproval", inputParameters, "https://example.com/form",
                null, mock(ActionContextAware.class, RETURNS_DEEP_STUBS)));

        assertEquals(1, counterCount(meterRegistry, "bytechef_question_delivery_failure"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_approval_delivery_failure"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_question_request"));
    }

    @Test
    void testAFailedDeliveryDoesNotWriteTheEmails() throws Exception {
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        when(approvalChannelFunction.apply(any(), any(), any(), any())).thenThrow(new IllegalStateException("down"));

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            new SimpleMeterRegistry(), approvalChannelFunction);

        Map<String, Object> inputParameters = Map.of(
            "formTitle", "Approve", "respondentEmails", List.of("ana@example.com"));

        ExecutionException executionException = assertThrows(
            ExecutionException.class,
            () -> service.executeApprovalChannel(
                COMPONENT_NAME, COMPONENT_VERSION, "slackApproval", inputParameters, "https://example.com/form",
                null, mock(ActionContextAware.class, RETURNS_DEEP_STUBS)));

        assertEquals(Map.of("formTitle", "Approve"), executionException.getInputParameters());

        String text = executionException.toString();

        assertFalse(text.contains("ana@example.com"));

        ArgumentCaptor<Parameters> inputParametersArgumentCaptor = ArgumentCaptor.forClass(Parameters.class);

        verify(approvalChannelFunction).apply(inputParametersArgumentCaptor.capture(), any(), any(), any());

        Parameters channelInputParameters = inputParametersArgumentCaptor.getValue();

        assertEquals(List.of("ana@example.com"), channelInputParameters.get("respondentEmails"));
    }

    @Test
    void testFormCountsAsAQuestion() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction);

        service.executeApprovalChannel(
            COMPONENT_NAME, COMPONENT_VERSION, "slackApproval",
            Map.of(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_FORM),
            "https://example.com/form", null, mock(ActionContextAware.class, RETURNS_DEEP_STUBS));

        assertEquals(1, counterCount(meterRegistry, "bytechef_question_request"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_approval_request"));
    }

    @Test
    void testExecuteApprovalChannelKeepsCountingAnApprovalWithoutARequestKind() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction);

        service.executeApprovalChannel(
            COMPONENT_NAME, COMPONENT_VERSION, "slackApproval", Map.of(), "https://example.com/form", null,
            mock(ActionContextAware.class, RETURNS_DEEP_STUBS));

        assertEquals(1, counterCount(meterRegistry, "bytechef_approval_request"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_question_request"));
    }

    @Test
    void testExecuteApprovalChannelOfADisabledComponentSendsNothing() {
        assertChannelRefused(
            componentName -> false, actionName -> true,
            "Component '" + COMPONENT_NAME + "' is disabled by an administrator and cannot be executed.",
            ComponentDisabledException.class);
    }

    @Test
    void testExecuteApprovalChannelOfADisabledElementSendsNothing() {
        assertChannelRefused(
            componentName -> true, actionName -> !"slackApproval".equals(actionName),
            "Action 'slackApproval' of component '" + COMPONENT_NAME +
                "' is disabled by an administrator and cannot be executed.",
            ComponentDisabledException.class);
    }

    @Test
    void testExecuteApprovalChannelWhoseCheckFailsSendsNothingAndHidesTheCause() {
        IllegalStateException exception = assertChannelRefused(
            componentName -> {
                throw new IllegalStateException("ERROR: relation component_policy does not exist");
            }, actionName -> true,
            "The request was not sent because ByteChef could not check whether an administrator disabled the " +
                "channel. Try again later.",
            IllegalStateException.class);

        assertNull(exception.getCause());
    }

    @Test
    void testExecuteApprovalChannelOfAnEnabledComponentIsSentWhenAnotherActionIsDisabled() throws Exception {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction,
            List.of(createVisibilityProvider(componentName -> true, actionName -> !"sendMessage".equals(actionName))));

        service.executeApprovalChannel(
            COMPONENT_NAME, COMPONENT_VERSION, "slackApproval", Map.of(), "https://example.com/form", null,
            mock(ActionContextAware.class, RETURNS_DEEP_STUBS));

        verify(approvalChannelFunction).apply(any(), any(), any(), any());

        assertEquals(1, counterCount(meterRegistry, "bytechef_approval_request"));
    }

    private <T extends RuntimeException> T assertChannelRefused(
        Predicate<String> componentVisible, Predicate<String> actionVisible, String message,
        Class<T> exceptionClass) {

        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ApprovalChannelFunction approvalChannelFunction = mock(ApprovalChannelFunction.class);

        ClusterElementDefinitionServiceImpl service = createApprovalChannelService(
            meterRegistry, approvalChannelFunction,
            List.of(createVisibilityProvider(componentVisible, actionVisible)));

        T exception = assertThrows(
            exceptionClass,
            () -> service.executeApprovalChannel(
                COMPONENT_NAME, COMPONENT_VERSION, "slackApproval", Map.of(), "https://example.com/form", null,
                mock(ActionContextAware.class, RETURNS_DEEP_STUBS)));

        assertEquals(message, exception.getMessage());
        assertEquals(1, counterCount(meterRegistry, "bytechef_approval_delivery_failure"));
        assertEquals(0, counterCount(meterRegistry, "bytechef_approval_request"));

        verifyNoInteractions(approvalChannelFunction);

        return exception;
    }

    private static ComponentVisibilityProvider createVisibilityProvider(
        Predicate<String> componentVisible, Predicate<String> actionVisible) {

        return new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return componentVisible.test(componentName);
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return actionVisible.test(actionName);
            }

            @Override
            public boolean isTriggerVisible(String componentName, String triggerName) {
                return true;
            }
        };
    }

    private ClusterElementDefinitionServiceImpl createApprovalChannelService(
        SimpleMeterRegistry meterRegistry, ApprovalChannelFunction approvalChannelFunction) {

        return createApprovalChannelService(meterRegistry, approvalChannelFunction, List.of());
    }

    @SuppressWarnings("unchecked")
    private ClusterElementDefinitionServiceImpl createApprovalChannelService(
        SimpleMeterRegistry meterRegistry, ApprovalChannelFunction approvalChannelFunction,
        List<ComponentVisibilityProvider> componentVisibilityProviders) {

        ObjectProvider<MeterRegistry> meterRegistryObjectProvider = mock(ObjectProvider.class);

        when(meterRegistryObjectProvider.getIfAvailable()).thenReturn(meterRegistry);

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn("slackApproval");
        when(elementDefinition.getElement()).thenAnswer(ignored -> approvalChannelFunction);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(elementDefinition));
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        return new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, componentVisibilityProviders, meterRegistryObjectProvider);
    }

    private static int counterCount(SimpleMeterRegistry meterRegistry, String metricName) {
        Counter counter = meterRegistry.find(metricName)
            .tag("channel", COMPONENT_NAME + "/slackApproval")
            .counter();

        return counter == null ? 0 : (int) counter.count();
    }

    private void mockClusterElementWithProperties(
        List<? extends com.bytechef.component.definition.Property> properties) {

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn("vectorStore");
        when(elementDefinition.getProperties()).thenAnswer(ignored -> properties);

        ComponentDefinition componentDefinition = createComponentDefinitionForError(List.of(elementDefinition));

        when(componentDefinitionRegistry.hasComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION)).thenReturn(true);
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);
    }

    private ClusterElementDefinition getToolClusterElementDefinition(
        List<? extends com.bytechef.component.definition.Property> properties) {

        return getToolClusterElementDefinition(properties, null);
    }

    private ClusterElementDefinition getToolClusterElementDefinition(
        List<? extends com.bytechef.component.definition.Property> properties, Object element) {

        return getClusterElementDefinition(
            new ClusterElementType("TOOLS", "tools", "Tools"), "TOOLS", properties, element);
    }

    private ClusterElementDefinition getClusterElementDefinition(
        ClusterElementType clusterElementType, String clusterElementTypeName,
        List<? extends com.bytechef.component.definition.Property> properties) {

        return getClusterElementDefinition(clusterElementType, clusterElementTypeName, properties, null);
    }

    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    private ClusterElementDefinition getClusterElementDefinition(
        ClusterElementType clusterElementType, String clusterElementTypeName,
        List<? extends com.bytechef.component.definition.Property> properties, Object element) {

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        lenient().doReturn(element)
            .when(elementDefinition)
            .getElement();
        when(elementDefinition.getName()).thenReturn("post");
        when(elementDefinition.getType()).thenReturn(clusterElementType);
        when(elementDefinition.getDescription()).thenReturn(Optional.empty());
        when(elementDefinition.getHelp()).thenReturn(Optional.empty());
        when(elementDefinition.getTitle()).thenReturn(Optional.of("post"));
        when(elementDefinition.getProperties()).thenReturn((List) properties);
        when(elementDefinition.getOutputDefinition()).thenReturn(Optional.empty());

        ComponentDefinition componentDefinition = createComponentDefinitionForMatch(List.of(elementDefinition));

        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);

        return clusterElementDefinitionService.getClusterElementDefinition(
            COMPONENT_NAME, COMPONENT_VERSION, "post", clusterElementTypeName);
    }

    private McpToolsProviderFunction mockMcpToolsProviderFunction(McpToolsProvider mcpToolsProvider)
        throws Exception {

        McpToolsProviderFunction mcpToolsProviderFunction = mock(McpToolsProviderFunction.class);

        when(mcpToolsProviderFunction.apply(any(Parameters.class), any(Parameters.class), any()))
            .thenReturn(mcpToolsProvider);

        mockClusterElement(mcpToolsProviderFunction);

        return mcpToolsProviderFunction;
    }

    private void mockToolCallbackProviderFunction(ToolCallbackProvider toolCallbackProvider) throws Exception {
        ToolCallbackProviderFunction toolCallbackProviderFunction = mock(ToolCallbackProviderFunction.class);

        when(toolCallbackProviderFunction.apply(any(Parameters.class), any(Parameters.class), any()))
            .thenReturn(toolCallbackProvider);

        mockClusterElement(toolCallbackProviderFunction);
    }

    private static class ClosableToolCallbackProvider implements ToolCallbackProvider, AutoCloseable {

        private final List<String> events = new ArrayList<>();
        private final RuntimeException closeFailure;

        private ClosableToolCallbackProvider(RuntimeException closeFailure) {
            this.closeFailure = closeFailure;
        }

        @Override
        public ToolCallback[] getToolCallbacks() {
            events.add("definitionsRead");

            ToolCallback toolCallback = mock(ToolCallback.class);

            when(toolCallback.getToolDefinition()).thenReturn(
                ToolDefinition.builder()
                    .name("notion-search")
                    .description("Searches")
                    .inputSchema("{}")
                    .build());

            return new ToolCallback[] {
                toolCallback
            };
        }

        @Override
        public void close() {
            events.add("closed");

            if (closeFailure != null) {
                throw closeFailure;
            }
        }
    }

    private void assertExecuteToolIsOnlyForAgents(Object element) {
        mockClusterElement(element);

        AgentToolOnlyException exception = assertThrows(
            AgentToolOnlyException.class,
            () -> clusterElementDefinitionService.executeTool(
                COMPONENT_NAME, COMPONENT_VERSION, MCP_TOOLS, Map.of("name", "John"), null, 1L, null, false));

        assertEquals(
            "The tool 'mcpTools' of the component 'testComponent' works only as a tool of an AI agent in a workflow. " +
                "It cannot be called from here.",
            exception.getMessage());
        assertEquals(Map.of("name", "John"), exception.getInputParameters());
    }

    private void mockClusterElement(Object element) {
        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(MCP_TOOLS);
        when(elementDefinition.getElement()).thenAnswer(ignored -> element);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(elementDefinition));
        when(componentDefinitionRegistry.getComponentDefinition(COMPONENT_NAME, COMPONENT_VERSION))
            .thenReturn(componentDefinition);
    }

    private static List<String> getPropertyNames(ClusterElementDefinition clusterElementDefinition) {
        return clusterElementDefinition.getProperties()
            .stream()
            .map(Property::getName)
            .toList();
    }

    private com.bytechef.component.definition.ClusterElementDefinition<?> createMatchableClusterElementDefinition(
        String name, ClusterElementType type) {

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(name);
        when(elementDefinition.getType()).thenReturn(type);
        when(elementDefinition.getDescription()).thenReturn(Optional.empty());
        when(elementDefinition.getHelp()).thenReturn(Optional.empty());
        when(elementDefinition.getTitle()).thenReturn(Optional.of(name));
        when(elementDefinition.getOutputDefinition()).thenReturn(Optional.empty());

        return elementDefinition;
    }

    private com.bytechef.component.definition.ClusterElementDefinition<?> createFilterOnlyClusterElementDefinition(
        String name, ClusterElementType type) {

        com.bytechef.component.definition.ClusterElementDefinition<?> elementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(elementDefinition.getName()).thenReturn(name);
        when(elementDefinition.getType()).thenReturn(type);

        return elementDefinition;
    }

    private ComponentDefinition createComponentDefinitionForMatch(
        List<com.bytechef.component.definition.ClusterElementDefinition<?>> clusterElementDefinitions) {

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(COMPONENT_NAME);
        when(componentDefinition.getClusterElements()).thenReturn(clusterElementDefinitions);
        when(componentDefinition.getIcon()).thenReturn(Optional.empty());

        return componentDefinition;
    }

    private ComponentDefinition createComponentDefinitionWithActionTool(String actionName) {
        ModifiableActionDefinition actionDefinition = action(actionName)
            .perform((PerformFunction) (inputParameters, connectionParameters, context) -> context);

        List<com.bytechef.component.definition.ClusterElementDefinition<?>> clusterElementDefinitions =
            List.of(tool(actionDefinition));

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(clusterElementDefinitions);

        return componentDefinition;
    }

    private ComponentDefinition createComponentDefinitionWithModelAndChatMemory() {
        com.bytechef.component.definition.ClusterElementDefinition<?> chatMemoryElementDefinition =
            mock(com.bytechef.component.definition.ClusterElementDefinition.class);

        when(chatMemoryElementDefinition.getType())
            .thenReturn(new ClusterElementType("CHAT_MEMORY", "chatMemory", "Chat Memory"));

        return createComponentDefinitionForMatch(
            List.of(
                createMatchableClusterElementDefinition("openai", new ClusterElementType("MODEL", "model", "Model")),
                chatMemoryElementDefinition));
    }

    private ComponentDefinition createComponentDefinitionForError(
        List<com.bytechef.component.definition.ClusterElementDefinition<?>> clusterElementDefinitions) {

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        lenient().when(componentDefinition.getName())
            .thenReturn(COMPONENT_NAME);
        when(componentDefinition.getClusterElements()).thenReturn(clusterElementDefinitions);

        return componentDefinition;
    }
}
