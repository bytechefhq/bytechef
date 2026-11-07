/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.tool.usage.tool;

import static com.bytechef.automation.configuration.domain.Workspace.DEFAULT_WORKSPACE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.tool.usage.config.AiToolUsageIntTestConfiguration;
import com.bytechef.ee.platform.ai.tool.usage.domain.AiToolUsage;
import com.bytechef.ee.platform.ai.tool.usage.domain.ToolUsageContext;
import com.bytechef.ee.platform.ai.tool.usage.repository.AiToolUsageRepository;
import com.bytechef.ee.platform.ai.tool.usage.service.ToolUsageRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AiToolUsageIntTestConfiguration.class)
class MeteredToolCallbackIntTest {

    private static final String TOOL_NAME = "scrape";
    private static final ToolUsageContext TOOL_USAGE_CONTEXT = new ToolUsageContext(DEFAULT_WORKSPACE_ID, 2L, 0, 3L);

    @Autowired
    private AiToolUsageRepository aiToolUsageRepository;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private ToolUsageRecorder toolUsageRecorder;

    private final ToolCallback delegate = mock(ToolCallback.class);

    @AfterEach
    void afterEach() {
        aiToolUsageRepository.deleteAll();
    }

    @Test
    void testCallRecordsSuccessfulResponseWithMetadata() {
        ToolContext toolContext = new ToolContext(Map.of());

        when(delegate.call("{\"size\":\"1024x1024\"}", toolContext)).thenReturn("{\"url\":\"https://example.com\"}");

        String response = createMeteredToolCallback().call("{\"size\":\"1024x1024\"}", toolContext);

        assertThat(response).isEqualTo("{\"url\":\"https://example.com\"}");

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getWorkspaceId()).isEqualTo(DEFAULT_WORKSPACE_ID);
        assertThat(aiToolUsage.getUserId()).isEqualTo(2L);
        assertThat(aiToolUsage.getEnvironment()).isZero();
        assertThat(aiToolUsage.getOwnerId()).isEqualTo(3L);
        assertThat(aiToolUsage.getToolName()).isEqualTo(TOOL_NAME);
        assertThat(aiToolUsage.getUnitCount()).isEqualTo(1);
        assertThat(aiToolUsage.getEstimatedCostUsd()).isEqualByComparingTo(AiToolUsageIntTestConfiguration.SCRAPE_RATE);
        assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"size\":\"1024x1024\"}");
    }

    @Test
    void testCallRecordsPlainTextResponse() {
        when(delegate.call(anyString(), any())).thenReturn("not json");

        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        Metrics.addRegistry(meterRegistry);

        try {
            String response = createMeteredToolCallback().call("{\"size\":\"512x512\"}", new ToolContext(Map.of()));

            assertThat(response).isEqualTo("not json");

            AiToolUsage aiToolUsage = findSingleAiToolUsage();

            assertThat(aiToolUsage.getToolName()).isEqualTo(TOOL_NAME);
            assertThat(aiToolUsage.getMetadataJson()).isEqualTo("{\"size\":\"512x512\"}");

            Counter counter = meterRegistry.find("bytechef.usage.tool_response_unparseable_total")
                .tag("toolName", TOOL_NAME)
                .counter();

            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meterRegistry);

            meterRegistry.close();
        }
    }

    @Test
    void testCallRecordsBlankResponseWithoutMetadata() {
        when(delegate.call(anyString(), any())).thenReturn("");

        createMeteredToolCallback().call("{\"quality\":\"hd\"}", new ToolContext(Map.of()));

        AiToolUsage aiToolUsage = findSingleAiToolUsage();

        assertThat(aiToolUsage.getToolName()).isEqualTo(TOOL_NAME);
        assertThat(aiToolUsage.getMetadataJson()).isNull();
    }

    private MeteredToolCallback createMeteredToolCallback() {
        return new MeteredToolCallback(
            delegate, TOOL_NAME, 1, toolUsageRecorder, context -> TOOL_USAGE_CONTEXT,
            MeteredToolCallback.singleStringField("size"), jsonMapper);
    }

    private AiToolUsage findSingleAiToolUsage() {
        List<AiToolUsage> aiToolUsages = (List<AiToolUsage>) aiToolUsageRepository.findAll();

        assertThat(aiToolUsages).hasSize(1);

        return aiToolUsages.getFirst();
    }
}
