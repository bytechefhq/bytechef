/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.auto.memory.remote.grpc;

import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryIdRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryNameRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryRemoteServiceGrpc;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.AiAutoMemoryResult;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.CreateAiAutoMemoryRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListAiAutoMemoriesRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListAllOwnersRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.ListPrincipalsRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemories;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemory;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemoryPrincipalCounts;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RenameAiAutoMemoryRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.UpdateAiAutoMemoryByIdRequest;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.UpdateAiAutoMemoryRequest;
import com.bytechef.platform.ai.auto.memory.AiAutoMemory;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryConcurrentModificationException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryNotFoundException;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryType;
import com.bytechef.platform.ai.auto.memory.DuplicateAiAutoMemoryNameException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiAutoMemoryRemoteServiceGrpcServer
    extends AiAutoMemoryRemoteServiceGrpc.AiAutoMemoryRemoteServiceImplBase {

    private final AiAutoMemoryService aiAutoMemoryService;

    @SuppressFBWarnings("EI")
    public AiAutoMemoryRemoteServiceGrpcServer(AiAutoMemoryService aiAutoMemoryService) {
        this.aiAutoMemoryService = aiAutoMemoryService;
    }

    @Override
    public void create(CreateAiAutoMemoryRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.create(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getName(),
                request.getTitle(), request.hasDescription() ? request.getDescription() : null,
                AiAutoMemoryType.valueOf(request.getMemoryType()), request.getContent())));
    }

    @Override
    public void delete(AiAutoMemoryNameRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.delete(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getName())));
    }

    @Override
    public void deleteById(AiAutoMemoryIdRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.deleteById(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getId())));
    }

    @Override
    public void findById(AiAutoMemoryIdRequest request, StreamObserver<AiAutoMemoryResult> responseObserver) {
        respond(responseObserver, () -> toResult(
            aiAutoMemoryService.findById(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getId())));
    }

    @Override
    public void list(ListAiAutoMemoriesRequest request, StreamObserver<RemoteAiAutoMemories> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.list(AiAutoMemoryProtoMapper.toOwner(request.getOwner()),
                AiAutoMemoryProtoMapper.toType(request.hasMemoryType(), request.getMemoryType()))));
    }

    @Override
    public void listAllOwners(ListAllOwnersRequest request, StreamObserver<RemoteAiAutoMemories> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.listAllOwners(request.getWorkspaceId(),
                AiAutoMemoryProtoMapper.toEnvironment(request.getEnvironment()),
                AiAutoMemoryProtoMapper.toType(request.hasMemoryType(), request.getMemoryType()))));
    }

    @Override
    public void listPrincipals(
        ListPrincipalsRequest request, StreamObserver<RemoteAiAutoMemoryPrincipalCounts> responseObserver) {
        respond(responseObserver,
            () -> AiAutoMemoryProtoMapper.toPrincipalCountsProto(aiAutoMemoryService.listPrincipals(
                request.getWorkspaceId(), AiAutoMemoryProtoMapper.toEnvironment(request.getEnvironment()))));
    }

    @Override
    public void read(AiAutoMemoryNameRequest request, StreamObserver<AiAutoMemoryResult> responseObserver) {
        respond(responseObserver, () -> toResult(
            aiAutoMemoryService.read(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getName())));
    }

    @Override
    public void rename(RenameAiAutoMemoryRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.rename(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getOldName(),
                request.getNewName())));
    }

    @Override
    public void update(UpdateAiAutoMemoryRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.update(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getName(),
                request.getExpectedVersion(), AiAutoMemoryProtoMapper.toPatch(request.getPatch()))));
    }

    @Override
    public void updateById(UpdateAiAutoMemoryByIdRequest request, StreamObserver<RemoteAiAutoMemory> responseObserver) {
        respond(responseObserver, () -> AiAutoMemoryProtoMapper.toProto(
            aiAutoMemoryService.updateById(AiAutoMemoryProtoMapper.toOwner(request.getOwner()), request.getId(),
                request.getExpectedVersion(), AiAutoMemoryProtoMapper.toPatch(request.getPatch()))));
    }

    private static <T> void respond(StreamObserver<T> responseObserver, Supplier<T> supplier) {
        T response;

        try {
            response = supplier.get();
        } catch (AiAutoMemoryNotFoundException exception) {
            responseObserver.onError(
                Status.NOT_FOUND.withDescription(exception.getMessage())
                    .asRuntimeException());

            return;
        } catch (AiAutoMemoryConcurrentModificationException exception) {
            responseObserver.onError(
                Status.ABORTED.withDescription(exception.getName())
                    .asRuntimeException());

            return;
        } catch (DuplicateAiAutoMemoryNameException exception) {
            responseObserver.onError(
                Status.ALREADY_EXISTS.withDescription(exception.getName())
                    .asRuntimeException());

            return;
        }

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    private static AiAutoMemoryResult toResult(Optional<AiAutoMemory> aiAutoMemoryOptional) {
        AiAutoMemoryResult.Builder builder = AiAutoMemoryResult.newBuilder();

        aiAutoMemoryOptional.map(AiAutoMemoryProtoMapper::toProto)
            .ifPresent(builder::setAiAutoMemory);

        return builder.build();
    }
}
