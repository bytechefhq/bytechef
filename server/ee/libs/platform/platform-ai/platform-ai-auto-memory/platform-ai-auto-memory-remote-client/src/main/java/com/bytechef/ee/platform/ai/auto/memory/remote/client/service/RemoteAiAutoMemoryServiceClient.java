/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.auto.memory.remote.client.service;

import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.AiAutoMemoryProtoMapper;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryIdRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryNameRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryRemoteServiceGrpc;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryResult;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.CreateAiAutoMemoryRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListAiAutoMemoriesRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListAllOwnersRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListPrincipalsRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RenameAiAutoMemoryRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.UpdateAiAutoMemoryByIdRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.UpdateAiAutoMemoryRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.ai.auto.memory.AiAutoMemory;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryConcurrentModificationException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryNotFoundException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPatch;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalCount;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryType;
import com.bytechef.platform.ai.auto.memory.DuplicateAiAutoMemoryNameException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteAiAutoMemoryServiceClient implements AiAutoMemoryService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteAiAutoMemoryServiceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public AiAutoMemory create(
        AiAutoMemoryOwner owner, String name, String title, @Nullable String description,
        AiAutoMemoryType memoryType, String content) {

        CreateAiAutoMemoryRequest.Builder builder = CreateAiAutoMemoryRequest.newBuilder()
            .setContent(content)
            .setMemoryType(memoryType.name())
            .setName(name)
            .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
            .setTitle(title);

        if (description != null) {
            builder.setDescription(description);
        }

        return call(() -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().create(builder.build())));
    }

    @Override
    public AiAutoMemory delete(AiAutoMemoryOwner owner, String name) {
        return call(
            () -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().delete(
                AiAutoMemoryNameRequest.newBuilder()
                    .setName(name)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .build())));
    }

    @Override
    public AiAutoMemory deleteById(AiAutoMemoryOwner owner, long memoryId) {
        return call(
            () -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().deleteById(
                AiAutoMemoryIdRequest.newBuilder()
                    .setId(memoryId)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .build())));
    }

    @Override
    public Optional<AiAutoMemory> findById(AiAutoMemoryOwner owner, long memoryId) {
        return call(
            () -> toOptional(getStub().findById(
                AiAutoMemoryIdRequest.newBuilder()
                    .setId(memoryId)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .build())));
    }

    @Override
    public List<AiAutoMemory> list(AiAutoMemoryOwner owner, @Nullable AiAutoMemoryType memoryType) {
        ListAiAutoMemoriesRequest.Builder builder = ListAiAutoMemoriesRequest.newBuilder()
            .setOwner(AiAutoMemoryProtoMapper.toProto(owner));

        if (memoryType != null) {
            builder.setMemoryType(memoryType.name());
        }

        return call(() -> AiAutoMemoryProtoMapper.toAiAutoMemories(getStub().list(builder.build())));
    }

    @Override
    public List<AiAutoMemory> listAllOwners(
        long workspaceId, Environment environment, @Nullable AiAutoMemoryType memoryType) {

        ListAllOwnersRequest.Builder builder = ListAllOwnersRequest.newBuilder()
            .setEnvironment(environment.ordinal())
            .setWorkspaceId(workspaceId);

        if (memoryType != null) {
            builder.setMemoryType(memoryType.name());
        }

        return call(() -> AiAutoMemoryProtoMapper.toAiAutoMemories(getStub().listAllOwners(builder.build())));
    }

    @Override
    public List<AiAutoMemoryPrincipalCount> listPrincipals(long workspaceId, Environment environment) {
        return call(
            () -> AiAutoMemoryProtoMapper.toPrincipalCounts(getStub().listPrincipals(
                ListPrincipalsRequest.newBuilder()
                    .setEnvironment(environment.ordinal())
                    .setWorkspaceId(workspaceId)
                    .build())));
    }

    @Override
    public Optional<AiAutoMemory> read(AiAutoMemoryOwner owner, String name) {
        return call(
            () -> toOptional(getStub().read(
                AiAutoMemoryNameRequest.newBuilder()
                    .setName(name)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .build())));
    }

    @Override
    public AiAutoMemory rename(AiAutoMemoryOwner owner, String oldName, String newName) {
        return call(
            () -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().rename(
                RenameAiAutoMemoryRequest.newBuilder()
                    .setNewName(newName)
                    .setOldName(oldName)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .build())));
    }

    @Override
    public AiAutoMemory update(
        AiAutoMemoryOwner owner, String name, long expectedVersion, AiAutoMemoryPatch patch) {

        return call(
            () -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().update(
                UpdateAiAutoMemoryRequest.newBuilder()
                    .setExpectedVersion(expectedVersion)
                    .setName(name)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .setPatch(AiAutoMemoryProtoMapper.toProto(patch))
                    .build())));
    }

    @Override
    public AiAutoMemory updateById(
        AiAutoMemoryOwner owner, long memoryId, long expectedVersion, AiAutoMemoryPatch patch) {

        return call(
            () -> AiAutoMemoryProtoMapper.toAiAutoMemory(getStub().updateById(
                UpdateAiAutoMemoryByIdRequest.newBuilder()
                    .setExpectedVersion(expectedVersion)
                    .setId(memoryId)
                    .setOwner(AiAutoMemoryProtoMapper.toProto(owner))
                    .setPatch(AiAutoMemoryProtoMapper.toProto(patch))
                    .build())));
    }

    private static <T> T call(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (StatusRuntimeException exception) {
            Status status = exception.getStatus();

            String description = String.valueOf(status.getDescription());

            throw switch (status.getCode()) {
                case ABORTED -> new AiAutoMemoryConcurrentModificationException(description, exception);
                case ALREADY_EXISTS -> new DuplicateAiAutoMemoryNameException(description, exception);
                case INVALID_ARGUMENT -> new IllegalArgumentException(description, exception);
                case NOT_FOUND -> new AiAutoMemoryNotFoundException(description);
                default -> exception;
            };
        }
    }

    private AiAutoMemoryRemoteServiceGrpc.AiAutoMemoryRemoteServiceBlockingStub getStub() {
        return AiAutoMemoryRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private static Optional<AiAutoMemory> toOptional(AiAutoMemoryResult aiAutoMemoryResult) {
        if (!aiAutoMemoryResult.hasAiAutoMemory()) {
            return Optional.empty();
        }

        return Optional.of(AiAutoMemoryProtoMapper.toAiAutoMemory(aiAutoMemoryResult.getAiAutoMemory()));
    }
}
