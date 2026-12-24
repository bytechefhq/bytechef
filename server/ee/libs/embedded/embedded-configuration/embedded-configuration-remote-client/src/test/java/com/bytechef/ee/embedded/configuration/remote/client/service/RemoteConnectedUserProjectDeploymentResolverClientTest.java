/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteConnectedUserProjectDeploymentResolverClientTest {

    private static final String CONNECTED_USER_IDS_URL =
        "http://configuration-app/remote/connected-user-project-deployment-resolver/get-connected-user-ids";
    private static final String IS_CONNECTED_USER_PROJECT_DEPLOYMENT_URL =
        "http://configuration-app/remote/connected-user-project-deployment-resolver" +
            "/is-connected-user-project-deployment/3";
    private static final String PROJECT_DEPLOYMENT_IDS_URL =
        "http://configuration-app/remote/connected-user-project-deployment-resolver/get-project-deployment-ids/7";

    private MockRestServiceServer mockRestServiceServer;
    private RemoteConnectedUserProjectDeploymentResolverClient remoteConnectedUserProjectDeploymentResolverClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteConnectedUserProjectDeploymentResolverClient = new RemoteConnectedUserProjectDeploymentResolverClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testGetConnectedUserIds() {
        mockRestServiceServer.expect(requestTo(CONNECTED_USER_IDS_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(TenantConstants.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId()))
            .andExpect(content().json("[3,5]"))
            .andRespond(withSuccess("{\"3\":7,\"5\":9}", MediaType.APPLICATION_JSON));

        Map<Long, Long> connectedUserIds =
            remoteConnectedUserProjectDeploymentResolverClient.getConnectedUserIds(List.of(3L, 5L));

        assertThat(connectedUserIds).containsExactlyInAnyOrderEntriesOf(Map.of(3L, 7L, 5L, 9L));

        mockRestServiceServer.verify();
    }

    @Test
    void testGetConnectedUserIdsOfNoDeploymentsSkipsTheRemoteCall() {
        assertThat(remoteConnectedUserProjectDeploymentResolverClient.getConnectedUserIds(List.of())).isEmpty();

        mockRestServiceServer.verify();
    }

    @Test
    void testGetProjectDeploymentIds() {
        mockRestServiceServer.expect(requestTo(PROJECT_DEPLOYMENT_IDS_URL))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header(TenantConstants.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId()))
            .andRespond(withSuccess("[3,5,11]", MediaType.APPLICATION_JSON));

        List<Long> projectDeploymentIds =
            remoteConnectedUserProjectDeploymentResolverClient.getProjectDeploymentIds(7L);

        assertThat(projectDeploymentIds).containsExactly(3L, 5L, 11L);

        mockRestServiceServer.verify();
    }

    @Test
    void testGetProjectDeploymentIdsReturnsEmptyList() {
        mockRestServiceServer.expect(requestTo(PROJECT_DEPLOYMENT_IDS_URL))
            .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(remoteConnectedUserProjectDeploymentResolverClient.getProjectDeploymentIds(7L)).isEmpty();

        mockRestServiceServer.verify();
    }

    @Test
    void testIsConnectedUserProjectDeployment() {
        mockRestServiceServer.expect(requestTo(IS_CONNECTED_USER_PROJECT_DEPLOYMENT_URL))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header(TenantConstants.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId()))
            .andRespond(withSuccess("true", MediaType.APPLICATION_JSON));

        assertThat(remoteConnectedUserProjectDeploymentResolverClient.isConnectedUserProjectDeployment(3L)).isTrue();

        mockRestServiceServer.verify();
    }
}
