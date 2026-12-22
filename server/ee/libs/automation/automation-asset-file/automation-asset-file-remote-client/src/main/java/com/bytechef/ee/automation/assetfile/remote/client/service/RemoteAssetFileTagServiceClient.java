/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.client.service;

import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.ee.automation.assetfile.remote.grpc.AssetFileProtoMapper;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileRemoteServiceGrpc;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.GetAssetFileTagsRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class RemoteAssetFileTagServiceClient implements AssetFileTagService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteAssetFileTagServiceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public List<Tag> getAllTags(long workspaceId) {
        return AssetFileProtoMapper.toTags(
            AssetFileRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
                .getAllTags(
                    GetAssetFileTagsRequest.newBuilder()
                        .setWorkspaceId(workspaceId)
                        .build()));
    }

    @Override
    public List<Tag> getTags(List<Long> tagIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateTags(long assetFileId, List<Tag> tags) {
        throw new UnsupportedOperationException();
    }
}
