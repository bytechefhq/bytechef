/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.workflow.task.dispatcher.subflow.CallableAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.CallableAiAgentDataSource.ResolvedAiAgent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteCallableAiAgentDataSourceClientTest {

    private MockRestServiceServer mockRestServiceServer;
    private RemoteCallableAiAgentDataSourceClient remoteCallableAiAgentDataSourceClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteCallableAiAgentDataSourceClient = new RemoteCallableAiAgentDataSourceClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testGetCallableAgents() {
        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/callable-ai-agent-data-source/get-callable-agents"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"search\":\"support\"}", JsonCompareMode.LENIENT))
            .andRespond(
                withSuccess(
                    "[{\"agentUuid\":\"agent-uuid\",\"title\":\"Support Bot\",\"description\":\"Helps.\"}]",
                    MediaType.APPLICATION_JSON));

        assertThat(remoteCallableAiAgentDataSourceClient.getCallableAgents("support"))
            .containsExactly(new CallableAiAgentEntry("agent-uuid", "Support Bot", "Helps."));

        mockRestServiceServer.verify();
    }

    @Test
    void testResolveAgent() {
        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/callable-ai-agent-data-source/resolve-agent"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"agentUuid\":\"agent-uuid\",\"callerWorkflowId\":\"caller-id\",\"editorEnvironment\":false}",
                    JsonCompareMode.LENIENT))
            .andRespond(
                withSuccess(
                    "{\"workflowUuid\":\"workflow-uuid\",\"name\":\"supportBot\",\"description\":\"Helps.\"}",
                    MediaType.APPLICATION_JSON));

        assertThat(remoteCallableAiAgentDataSourceClient.resolveAgent("agent-uuid", "caller-id", false))
            .isEqualTo(new ResolvedAiAgent("workflow-uuid", "supportBot", "Helps."));

        mockRestServiceServer.verify();
    }
}
