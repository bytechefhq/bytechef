/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.auto.memory.remote.grpc;

import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemories;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemory;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemoryOwner;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemoryPatch;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemoryPrincipalCount;
import com.bytechef.ee.platform.ai.auto.memory.remote.grpc.proto.RemoteAiAutoMemoryPrincipalCounts;
import com.bytechef.platform.ai.auto.memory.AiAutoMemory;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPatch;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalCount;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalType;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryType;
import com.bytechef.platform.configuration.domain.Environment;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiAutoMemoryProtoMapper {

    private AiAutoMemoryProtoMapper() {
    }

    public static AiAutoMemory toAiAutoMemory(RemoteAiAutoMemory remoteAiAutoMemory) {
        return AiAutoMemory.restore(
            toOwner(remoteAiAutoMemory.getOwner()), remoteAiAutoMemory.getId(), remoteAiAutoMemory.getName(),
            remoteAiAutoMemory.getTitle(),
            remoteAiAutoMemory.hasDescription() ? remoteAiAutoMemory.getDescription() : null,
            AiAutoMemoryType.valueOf(remoteAiAutoMemory.getMemoryType()), remoteAiAutoMemory.getContent(),
            remoteAiAutoMemory.hasCreatedAt() ? LocalDateTime.parse(remoteAiAutoMemory.getCreatedAt()) : null,
            remoteAiAutoMemory.hasUpdatedAt() ? LocalDateTime.parse(remoteAiAutoMemory.getUpdatedAt()) : null,
            remoteAiAutoMemory.getVersion());
    }

    public static List<AiAutoMemory> toAiAutoMemories(RemoteAiAutoMemories remoteAiAutoMemories) {
        return remoteAiAutoMemories.getAiAutoMemoriesList()
            .stream()
            .map(AiAutoMemoryProtoMapper::toAiAutoMemory)
            .toList();
    }

    public static Environment toEnvironment(int environment) {
        return Environment.values()[environment];
    }

    public static AiAutoMemoryOwner toOwner(RemoteAiAutoMemoryOwner remoteAiAutoMemoryOwner) {
        return new AiAutoMemoryOwner(
            remoteAiAutoMemoryOwner.getWorkspaceId(),
            AiAutoMemoryPrincipalType.valueOf(remoteAiAutoMemoryOwner.getPrincipalType()),
            remoteAiAutoMemoryOwner.getPrincipalId(), toEnvironment(remoteAiAutoMemoryOwner.getEnvironment()));
    }

    public static AiAutoMemoryPatch toPatch(RemoteAiAutoMemoryPatch remoteAiAutoMemoryPatch) {
        return new AiAutoMemoryPatch(
            remoteAiAutoMemoryPatch.hasTitle() ? remoteAiAutoMemoryPatch.getTitle() : null,
            remoteAiAutoMemoryPatch.hasDescription() ? remoteAiAutoMemoryPatch.getDescription() : null,
            toType(remoteAiAutoMemoryPatch.hasMemoryType(), remoteAiAutoMemoryPatch.getMemoryType()),
            remoteAiAutoMemoryPatch.hasContent() ? remoteAiAutoMemoryPatch.getContent() : null);
    }

    public static List<AiAutoMemoryPrincipalCount> toPrincipalCounts(
        RemoteAiAutoMemoryPrincipalCounts remoteAiAutoMemoryPrincipalCounts) {

        return remoteAiAutoMemoryPrincipalCounts.getPrincipalCountsList()
            .stream()
            .map(remoteAiAutoMemoryPrincipalCount -> new AiAutoMemoryPrincipalCount(
                AiAutoMemoryPrincipalType.valueOf(remoteAiAutoMemoryPrincipalCount.getPrincipalType()),
                remoteAiAutoMemoryPrincipalCount.getPrincipalId(), remoteAiAutoMemoryPrincipalCount.getMemoryCount()))
            .toList();
    }

    public static RemoteAiAutoMemory toProto(AiAutoMemory aiAutoMemory) {
        AiAutoMemoryType memoryType = aiAutoMemory.getMemoryType();

        RemoteAiAutoMemory.Builder builder = RemoteAiAutoMemory.newBuilder()
            .setContent(aiAutoMemory.getContent())
            .setId(aiAutoMemory.getId())
            .setMemoryType(memoryType.name())
            .setName(aiAutoMemory.getName())
            .setOwner(toProto(aiAutoMemory.getOwner()))
            .setTitle(aiAutoMemory.getTitle())
            .setVersion(aiAutoMemory.getVersion());

        if (aiAutoMemory.getDescription() != null) {
            builder.setDescription(aiAutoMemory.getDescription());
        }

        LocalDateTime createdAt = aiAutoMemory.getCreatedAt();

        if (createdAt != null) {
            builder.setCreatedAt(createdAt.toString());
        }

        LocalDateTime updatedAt = aiAutoMemory.getUpdatedAt();

        if (updatedAt != null) {
            builder.setUpdatedAt(updatedAt.toString());
        }

        return builder.build();
    }

    public static RemoteAiAutoMemoryOwner toProto(AiAutoMemoryOwner owner) {
        AiAutoMemoryPrincipalType principalType = owner.principalType();
        Environment environment = owner.environment();

        return RemoteAiAutoMemoryOwner.newBuilder()
            .setEnvironment(environment.ordinal())
            .setPrincipalId(owner.principalId())
            .setPrincipalType(principalType.name())
            .setWorkspaceId(owner.workspaceId())
            .build();
    }

    public static RemoteAiAutoMemoryPatch toProto(AiAutoMemoryPatch patch) {
        RemoteAiAutoMemoryPatch.Builder builder = RemoteAiAutoMemoryPatch.newBuilder();

        if (patch.title() != null) {
            builder.setTitle(patch.title());
        }

        if (patch.description() != null) {
            builder.setDescription(patch.description());
        }

        AiAutoMemoryType memoryType = patch.memoryType();

        if (memoryType != null) {
            builder.setMemoryType(memoryType.name());
        }

        if (patch.content() != null) {
            builder.setContent(patch.content());
        }

        return builder.build();
    }

    public static RemoteAiAutoMemories toProto(List<AiAutoMemory> aiAutoMemories) {
        return RemoteAiAutoMemories.newBuilder()
            .addAllAiAutoMemories(
                aiAutoMemories.stream()
                    .map(AiAutoMemoryProtoMapper::toProto)
                    .toList())
            .build();
    }

    public static RemoteAiAutoMemoryPrincipalCounts toPrincipalCountsProto(
        List<AiAutoMemoryPrincipalCount> aiAutoMemoryPrincipalCounts) {

        RemoteAiAutoMemoryPrincipalCounts.Builder builder = RemoteAiAutoMemoryPrincipalCounts.newBuilder();

        for (AiAutoMemoryPrincipalCount aiAutoMemoryPrincipalCount : aiAutoMemoryPrincipalCounts) {
            AiAutoMemoryPrincipalType principalType = aiAutoMemoryPrincipalCount.principalType();

            builder.addPrincipalCounts(
                RemoteAiAutoMemoryPrincipalCount.newBuilder()
                    .setMemoryCount(aiAutoMemoryPrincipalCount.memoryCount())
                    .setPrincipalId(aiAutoMemoryPrincipalCount.principalId())
                    .setPrincipalType(principalType.name()));
        }

        return builder.build();
    }

    public static @Nullable AiAutoMemoryType toType(boolean present, String memoryType) {
        return present ? AiAutoMemoryType.valueOf(memoryType) : null;
    }
}
