/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteProjectDeploymentServiceClientTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .findAndAddModules()
        .build();

    @Test
    void testGetProjectDeployment() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteProjectDeploymentServiceClient remoteProjectDeploymentServiceClient =
            new RemoteProjectDeploymentServiceClient(new LoadBalancedRestClient(restClientBuilder));

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setId(9L);
        projectDeployment.setProjectId(7L);
        projectDeployment.setTagIds(List.of(5L));

        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/project/deployment-service/get-project/deployment/9"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(JSON_MAPPER.writeValueAsString(projectDeployment), MediaType.APPLICATION_JSON));

        ProjectDeployment fetchedProjectDeployment = remoteProjectDeploymentServiceClient.getProjectDeployment(9L);

        assertThat(fetchedProjectDeployment.getId()).isEqualTo(9L);
        assertThat(fetchedProjectDeployment.getProjectId()).isEqualTo(7L);

        mockRestServiceServer.verify();
    }
}
