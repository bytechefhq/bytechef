/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.ee.automation.configuration.remote.grpc.ProjectOwnershipRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteProjectOwnershipServiceClientTest {

    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteProjectOwnershipServiceClient remoteProjectOwnershipServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ProjectOwnershipRemoteServiceGrpcServer(projectOwnershipService), List.of(), List.of());

        remoteProjectOwnershipServiceClient = new RemoteProjectOwnershipServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetProjectDeploymentOwnerReferences() {
        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferences = Map.of(
            1L, new ProjectDeploymentOwnerReference(ProjectDeploymentOwner.MCP_SERVER, "Support tools"),
            2L, new ProjectDeploymentOwnerReference(ProjectDeploymentOwner.EMBEDDED, null));

        when(projectOwnershipService.getProjectDeploymentOwnerReferences(List.of(1L, 2L, 3L)))
            .thenReturn(projectDeploymentOwnerReferences);

        assertThat(
            remoteProjectOwnershipServiceClient.getProjectDeploymentOwnerReferences(List.of(1L, 2L, 3L)))
                .isEqualTo(projectDeploymentOwnerReferences);
    }

    @Test
    void testGetOwnedIds() {
        when(
            projectOwnershipService.getOwnedProjectDeploymentIds(
                List.of(1L, 2L), ProjectDeploymentOwner.API_COLLECTION)).thenReturn(Set.of(2L));
        when(
            projectOwnershipService.getOwnedProjectIds(
                List.of(3L, 4L), Set.of(ProjectOwner.EMBEDDED_AUTOMATION_PROJECT))).thenReturn(Set.of(4L));

        assertThat(
            remoteProjectOwnershipServiceClient.getOwnedProjectDeploymentIds(
                List.of(1L, 2L), ProjectDeploymentOwner.API_COLLECTION)).containsExactly(2L);
        assertThat(
            remoteProjectOwnershipServiceClient.getOwnedProjectIds(
                List.of(3L, 4L), Set.of(ProjectOwner.EMBEDDED_AUTOMATION_PROJECT))).containsExactly(4L);
    }

    @Test
    void testNoIdsNeedNoCall() {
        assertThat(remoteProjectOwnershipServiceClient.getProjectDeploymentOwnerReferences(List.of())).isEmpty();
        assertThat(
            remoteProjectOwnershipServiceClient.getOwnedProjectIds(List.of(), Set.of())).isEmpty();

        verifyNoInteractions(projectOwnershipService);
    }
}
