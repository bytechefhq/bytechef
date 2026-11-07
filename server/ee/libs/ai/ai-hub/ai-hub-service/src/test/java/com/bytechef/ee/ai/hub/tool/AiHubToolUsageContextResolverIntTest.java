/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.AiHubChatServiceIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.platform.ai.tool.usage.domain.ToolUsageContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubChatServiceIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
class AiHubToolUsageContextResolverIntTest {

    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 7L;
    private static final long WORKSPACE_ID = 3L;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @MockitoSpyBean
    private AiHubChatService aiHubChatService;

    private Function<ToolContext, ToolUsageContext> contextResolver;

    @BeforeEach
    void beforeEach() {
        contextResolver = AiHubToolUsageContextResolver.create(aiHubChatService, "firecrawl_scrape");
    }

    @AfterEach
    void afterEach() {
        aiHubChatRepository.deleteAll();
    }

    @Test
    void testCreateResolvesWorkspaceUserEnvironmentAndChat() {
        AiHubChat aiHubChat = aiHubChatService.create(WORKSPACE_ID, USER_ID, 1, THREAD_ID);

        ToolUsageContext toolUsageContext = contextResolver.apply(createToolContext(THREAD_ID));

        assertThat(toolUsageContext).isEqualTo(new ToolUsageContext(WORKSPACE_ID, USER_ID, 1, aiHubChat.getId()));
    }

    @Test
    void testCreateKeepsUsageWhenChatIsNotFound() {
        ToolUsageContext toolUsageContext = contextResolver.apply(createToolContext(THREAD_ID));

        assertThat(toolUsageContext).isEqualTo(new ToolUsageContext(WORKSPACE_ID, USER_ID, 1, null));
    }

    @Test
    void testCreateKeepsUsageWhenChatLookupFails() {
        aiHubChatService.create(WORKSPACE_ID, USER_ID, 1, THREAD_ID);

        doThrow(new IllegalStateException("database down")).when(aiHubChatService)
            .findByThreadId(THREAD_ID);

        ToolUsageContext toolUsageContext = contextResolver.apply(createToolContext(THREAD_ID));

        assertThat(toolUsageContext).isEqualTo(new ToolUsageContext(WORKSPACE_ID, USER_ID, 1, null));
    }

    @Test
    void testCreateSkipsChatLookupWithoutThreadId() {
        ToolUsageContext toolUsageContext = contextResolver.apply(createToolContext(null));

        assertThat(toolUsageContext).isEqualTo(new ToolUsageContext(WORKSPACE_ID, USER_ID, 1, null));

        verify(aiHubChatService, never()).findByThreadId(anyString());
    }

    @Test
    void testCreateReturnsNullWithoutInvocationContext() {
        assertThat(contextResolver.apply(new ToolContext(Map.of()))).isNull();
        assertThat(contextResolver.apply(null)).isNull();
    }

    private static ToolContext createToolContext(@Nullable String threadId) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(WORKSPACE_ID)
            .userId(USER_ID)
            .environmentId(1L)
            .conversationId(threadId)
            .build();

        return new ToolContext(agentToolInvocationContext.toToolContext());
    }
}
