/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static com.bytechef.automation.configuration.domain.Workspace.DEFAULT_WORKSPACE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.AiHubChatServiceIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.platform.ai.tool.usage.domain.AiToolUsage;
import com.bytechef.ee.platform.ai.tool.usage.repository.AiToolUsageRepository;
import com.bytechef.ee.platform.ai.tool.usage.service.ToolUsageRecorder;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubChatServiceIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-tool-usage-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiHubToolUsageMeterIntTest {

    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 7L;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubChatService aiHubChatService;

    @Autowired
    private AiToolUsageRepository aiToolUsageRepository;

    @Autowired
    private ObjectProvider<ToolUsageRecorder> toolUsageRecorderProvider;

    @AfterEach
    void afterEach() {
        aiToolUsageRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    void testMeterLeavesTheToolCallbackUnmeteredWithoutARecorder() {
        AiHubToolUsageMeter aiHubToolUsageMeter = new AiHubToolUsageMeter(
            aiHubChatService, new JsonMapper(),
            new StaticListableBeanFactory().getBeanProvider(ToolUsageRecorder.class));

        ToolCallback toolCallback = toolCallback("createSlideDeck", "{\"fileId\":\"1\"}");

        assertThat(aiHubToolUsageMeter.meter(toolCallback, "pptx_generate", "title")).isSameAs(toolCallback);
    }

    @Test
    void testMeteredToolCallbackRecordsAUsageRowWithTheMetadataField() {
        AiHubChat aiHubChat = aiHubChatService.create(DEFAULT_WORKSPACE_ID, USER_ID, 2, THREAD_ID);

        ToolCallback meteredToolCallback = newToolUsageMeter().meter(
            toolCallback("createSlideDeck", "{\"fileId\":\"1\"}"), "pptx_generate", "title");

        meteredToolCallback.call("{\"title\":\"Q3 roadmap\",\"slides\":[{\"title\":\"Goals\"}]}", toolContext());

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getWorkspaceId()).isEqualTo(DEFAULT_WORKSPACE_ID);
        assertThat(aiToolUsage.getUserId()).isEqualTo(USER_ID);
        assertThat(aiToolUsage.getEnvironment()).isEqualTo(2);
        assertThat(aiToolUsage.getOwnerId()).isEqualTo(aiHubChat.getId());
        assertThat(aiToolUsage.getToolName()).isEqualTo("pptx_generate");
        assertThat(aiToolUsage.getUnitCount()).isEqualTo(1);
        assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"title\":\"Q3 roadmap\"}");
    }

    @Test
    void testMeteredToolCallbackSkipsErrorResults() {
        ToolCallback meteredToolCallback = newToolUsageMeter().meter(
            toolCallback("createSlideDeck", "{\"error\":\"title is required\"}"), "pptx_generate", "title");

        meteredToolCallback.call("{\"slides\":[]}", toolContext());

        assertThat(aiToolUsageRepository.count()).isZero();
    }

    @Test
    void testMeteredWebSearchCallRecordsAToolUsageRow() {
        AiHubChat aiHubChat = aiHubChatService.create(DEFAULT_WORKSPACE_ID, USER_ID, 2, THREAD_ID);

        ToolCallback meteredToolCallback = newResearchToolCallbackFactory(mock(ChatClient.class))
            .meter(List.of(toolCallback("braveWebSearch", "{\"results\":[]}")))
            .getFirst();

        meteredToolCallback.call("{\"query\":\"workflow automation vendors\"}", toolContext());

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getOwnerId()).isEqualTo(aiHubChat.getId());
        assertThat(aiToolUsage.getToolName()).isEqualTo("brave_search");
        assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"query\":\"workflow automation vendors\"}");
    }

    @Test
    void testMeteredWebSearchCallSkipsErrorResults() {
        ToolCallback meteredToolCallback = newResearchToolCallbackFactory(mock(ChatClient.class))
            .meter(List.of(toolCallback("webSearch", "{\"error\":\"rate limited\"}")))
            .getFirst();

        meteredToolCallback.call("{\"query\":\"anything\"}", toolContext());

        assertThat(aiToolUsageRepository.count()).isZero();
    }

    @Test
    void testResearchHandsTheSubagentMeteredToolsAndTheParentContext() {
        AiHubChat aiHubChat = aiHubChatService.create(DEFAULT_WORKSPACE_ID, USER_ID, 2, THREAD_ID);

        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);
        AtomicReference<List<ToolCallback>> subagentToolCallbacks = new AtomicReference<>();
        AtomicReference<Map<String, Object>> subagentToolContext = new AtomicReference<>();

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        when(requestSpec.tools(any(Object[].class))).thenAnswer(invocation -> {
            subagentToolCallbacks.set(invocation.getArgument(0));

            return requestSpec;
        });
        when(requestSpec.toolContext(anyMap())).thenAnswer(invocation -> {
            subagentToolContext.set(invocation.getArgument(0));

            return requestSpec;
        });
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenAnswer(invocation -> {
            List<ToolCallback> toolCallbacks = subagentToolCallbacks.get();

            ToolCallback toolCallback = toolCallbacks.getFirst();

            toolCallback.call("{\"query\":\"ipaas pricing\"}", new ToolContext(subagentToolContext.get()));

            return "# Report";
        });

        ToolCallback researchToolCallback = newResearchToolCallbackFactory(chatClient)
            .create(List.of(toolCallback("webSearch", "{\"results\":[]}")));

        String result = researchToolCallback.call("{\"topic\":\"iPaaS pricing\"}", toolContext());

        assertThat(result).contains("# Report");

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getWorkspaceId()).isEqualTo(DEFAULT_WORKSPACE_ID);
        assertThat(aiToolUsage.getUserId()).isEqualTo(USER_ID);
        assertThat(aiToolUsage.getEnvironment()).isEqualTo(2);
        assertThat(aiToolUsage.getOwnerId()).isEqualTo(aiHubChat.getId());
        assertThat(aiToolUsage.getToolName()).isEqualTo("firecrawl_search");
        assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"query\":\"ipaas pricing\"}");
    }

    @Test
    void testRecordRecordsAUsageRow() {
        AiHubChat aiHubChat = aiHubChatService.create(DEFAULT_WORKSPACE_ID, USER_ID, 2, THREAD_ID);

        newToolUsageMeter().record(toolContext(), "openai_image", 5L, Map.of("size", "1024x1792"));

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getOwnerId()).isEqualTo(aiHubChat.getId());
        assertThat(aiToolUsage.getToolName()).isEqualTo("openai_image");
        assertThat(aiToolUsage.getDurationMs()).isEqualTo(5);
        assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"size\":\"1024x1792\"}");
    }

    @Test
    void testRecordSkipsACallWithoutAWorkspace() {
        newToolUsageMeter().record(null, "openai_image", 5L, Map.of("size", "1024x1024"));

        assertThat(aiToolUsageRepository.count()).isZero();
    }

    private AiToolUsage findSingleAiToolUsage() {
        List<AiToolUsage> aiToolUsages = (List<AiToolUsage>) aiToolUsageRepository.findAll();

        assertThat(aiToolUsages).hasSize(1);

        return aiToolUsages.getFirst();
    }

    private AiHubToolUsageMeter newToolUsageMeter() {
        return new AiHubToolUsageMeter(aiHubChatService, new JsonMapper(), toolUsageRecorderProvider);
    }

    private ResearchToolCallbackFactory newResearchToolCallbackFactory(ChatClient chatClient) {
        return new ResearchToolCallbackFactory(candidateChatModel -> chatClient, null, newToolUsageMeter());
    }

    private static ToolCallback toolCallback(String name, String result) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .description("A metered tool")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(anyString(), any())).thenReturn(result);

        return toolCallback;
    }

    private static ToolContext toolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(DEFAULT_WORKSPACE_ID)
            .userId(USER_ID)
            .environmentId(2L)
            .conversationId(THREAD_ID)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
