/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.auto.memory.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.AiAutoMemoryRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.ai.auto.memory.AiAutoMemory;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryConcurrentModificationException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryNotFoundException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPatch;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalCount;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalType;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryType;
import com.bytechef.platform.ai.auto.memory.DuplicateAiAutoMemoryNameException;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteAiAutoMemoryServiceClientTest {

    private static final AiAutoMemoryOwner OWNER = new AiAutoMemoryOwner(
        1L, AiAutoMemoryPrincipalType.PROJECT_DEPLOYMENT, 2L, Environment.PRODUCTION);
    private static final AiAutoMemory AI_AUTO_MEMORY = AiAutoMemory.restore(
        OWNER, 3L, "tone", "Tone", null, AiAutoMemoryType.values()[0], "Be brief", LocalDateTime.of(2026, 1, 2, 3, 4),
        null, 4L);

    private final AiAutoMemoryService aiAutoMemoryService = mock(AiAutoMemoryService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteAiAutoMemoryServiceClient remoteAiAutoMemoryServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new AiAutoMemoryRemoteServiceGrpcServer(aiAutoMemoryService), List.of(), List.of());

        remoteAiAutoMemoryServiceClient = new RemoteAiAutoMemoryServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testCreate() {
        when(aiAutoMemoryService.create(
            OWNER, "tone", "Tone", null, AiAutoMemoryType.values()[0], "Be brief"))
                .thenReturn(AI_AUTO_MEMORY);

        assertThat(
            remoteAiAutoMemoryServiceClient.create(
                OWNER, "tone", "Tone", null, AiAutoMemoryType.values()[0], "Be brief"))
                    .usingRecursiveComparison()
                    .isEqualTo(AI_AUTO_MEMORY);
    }

    @Test
    void testExceptionsOfTheServiceReachTheCaller() {
        AiAutoMemoryPatch patch = new AiAutoMemoryPatch("Voice", null, null, null);

        when(aiAutoMemoryService.delete(OWNER, "tone")).thenThrow(new AiAutoMemoryNotFoundException("No such memory"));
        when(aiAutoMemoryService.rename(OWNER, "tone", "voice"))
            .thenThrow(new DuplicateAiAutoMemoryNameException("voice"));
        when(aiAutoMemoryService.updateById(OWNER, 3L, 4L, patch))
            .thenThrow(new AiAutoMemoryConcurrentModificationException("tone"));

        assertThatThrownBy(() -> remoteAiAutoMemoryServiceClient.delete(OWNER, "tone"))
            .isInstanceOf(AiAutoMemoryNotFoundException.class)
            .hasMessage("No such memory");
        assertThatThrownBy(() -> remoteAiAutoMemoryServiceClient.rename(OWNER, "tone", "voice"))
            .isInstanceOfSatisfying(
                DuplicateAiAutoMemoryNameException.class,
                exception -> assertThat(exception.getName()).isEqualTo("voice"));
        assertThatThrownBy(() -> remoteAiAutoMemoryServiceClient.updateById(OWNER, 3L, 4L, patch))
            .isInstanceOfSatisfying(
                AiAutoMemoryConcurrentModificationException.class,
                exception -> assertThat(exception.getName()).isEqualTo("tone"));
    }

    @Test
    void testIsAvailable() {
        assertThat(remoteAiAutoMemoryServiceClient.isAvailable()).isTrue();
    }

    @Test
    void testList() {
        when(aiAutoMemoryService.list(OWNER, null)).thenReturn(List.of(AI_AUTO_MEMORY));

        assertThat(remoteAiAutoMemoryServiceClient.list(OWNER, null))
            .usingRecursiveComparison()
            .isEqualTo(List.of(AI_AUTO_MEMORY));
    }

    @Test
    void testListPrincipals() {
        List<AiAutoMemoryPrincipalCount> aiAutoMemoryPrincipalCounts = List.of(
            new AiAutoMemoryPrincipalCount(AiAutoMemoryPrincipalType.PROJECT_DEPLOYMENT, 2L, 5));

        when(aiAutoMemoryService.listPrincipals(1L, Environment.PRODUCTION)).thenReturn(aiAutoMemoryPrincipalCounts);

        assertThat(remoteAiAutoMemoryServiceClient.listPrincipals(1L, Environment.PRODUCTION))
            .isEqualTo(aiAutoMemoryPrincipalCounts);
    }

    @Test
    void testRead() {
        when(aiAutoMemoryService.read(OWNER, "tone")).thenReturn(Optional.of(AI_AUTO_MEMORY));

        assertThat(remoteAiAutoMemoryServiceClient.read(OWNER, "tone"))
            .get()
            .usingRecursiveComparison()
            .isEqualTo(AI_AUTO_MEMORY);
        assertThat(remoteAiAutoMemoryServiceClient.read(OWNER, "voice")).isEmpty();
    }
}
