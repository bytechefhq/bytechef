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
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
class RemoteProjectServiceClientTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .findAndAddModules()
        .build();

    private MockRestServiceServer mockRestServiceServer;
    private RemoteProjectServiceClient remoteProjectServiceClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteProjectServiceClient = new RemoteProjectServiceClient(new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testFetchWorkflowProject() {
        Project project = Project.builder()
            .categoryId(3L)
            .id(7L)
            .name("rules project")
            .tagIds(List.of(5L))
            .version(1)
            .workspaceId(42L)
            .build();

        project.publish("first version");
        project.setUuid(UUID.randomUUID());

        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/project-service/fetch-workflow-project/workflow-1"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(JSON_MAPPER.writeValueAsString(project), MediaType.APPLICATION_JSON));

        Optional<Project> projectOptional = remoteProjectServiceClient.fetchWorkflowProject("workflow-1");

        assertThat(projectOptional)
            .hasValueSatisfying(fetchedProject -> {
                assertThat(fetchedProject.getId()).isEqualTo(7L);
                assertThat(fetchedProject.getWorkspaceId()).isEqualTo(42L);
            });

        mockRestServiceServer.verify();
    }

    @Test
    void testFetchWorkflowProjectOutsideAnyProject() {
        mockRestServiceServer
            .expect(requestTo("http://configuration-app/remote/project-service/fetch-workflow-project/workflow-1"))
            .andRespond(withNoContent());

        assertThat(remoteProjectServiceClient.fetchWorkflowProject("workflow-1")).isEmpty();

        mockRestServiceServer.verify();
    }
}
