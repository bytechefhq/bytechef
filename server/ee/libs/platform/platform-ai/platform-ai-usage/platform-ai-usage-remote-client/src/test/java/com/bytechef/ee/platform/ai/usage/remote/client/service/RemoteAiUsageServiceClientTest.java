/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.client.service;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteAiUsageServiceClientTest {

    private static final String EVENT_JSON = """
        {
          "context": {
            "source": "WORKFLOW",
            "tenantId": "public",
            "environmentId": 2,
            "platformType": "AUTOMATION",
            "jobId": 5,
            "workflowId": "workflow-1"
          },
          "provider": "openAi",
          "model": "gpt-5.1",
          "inputTokens": 1000,
          "outputTokens": 100,
          "durationMs": 150,
          "createdDate": "2026-12-16T10:00:00Z"
        }
        """;

    @Test
    void testSavePostsTheEventToTheConfigurationApp() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        mockRestServiceServer.expect(requestTo("http://configuration-app/remote/ai-usage-service/save"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json(EVENT_JSON))
            .andRespond(withNoContent());

        RemoteAiUsageServiceClient remoteAiUsageServiceClient = new RemoteAiUsageServiceClient(
            new LoadBalancedRestClient(restClientBuilder));

        remoteAiUsageServiceClient.save(createEvent());

        mockRestServiceServer.verify();
    }

    private static AiUsageEvent createEvent() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .environmentId(2L)
            .jobId(5L)
            .platformType(PlatformType.AUTOMATION)
            .workflowId("workflow-1")
            .build();

        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150,
            Instant.parse("2026-12-16T10:00:00Z"));
    }
}
