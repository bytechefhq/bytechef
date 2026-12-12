/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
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
class RemoteSubflowResolverClientTest {

    @Test
    void testResolveSubflow() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/subflow-resolver/resolve-subflow"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"workflowUuid\":\"workflow-uuid\",\"triggerName\":\"newWorkflowCall\"," +
                        "\"editorEnvironment\":false}",
                    JsonCompareMode.LENIENT))
            .andRespond(
                withSuccess(
                    "{\"workflowId\":\"workflow-id\",\"inputsName\":\"trigger_1\"}", MediaType.APPLICATION_JSON));

        RemoteSubflowResolverClient remoteSubflowResolverClient = new RemoteSubflowResolverClient(
            new LoadBalancedRestClient(restClientBuilder));

        assertThat(remoteSubflowResolverClient.resolveSubflow("workflow-uuid", "newWorkflowCall", false))
            .isEqualTo(new Subflow("workflow-id", "trigger_1"));

        mockRestServiceServer.verify();
    }
}
