/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsRemoteServiceGrpc;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsRemoteServiceGrpc.ComponentRuleSettingsRemoteServiceBlockingStub;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsRequest;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsResponse;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteComponentRuleSettingsServiceClient implements ComponentRuleSettingsService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private static final Logger log = LoggerFactory.getLogger(RemoteComponentRuleSettingsServiceClient.class);

    private final GrpcChannels grpcChannels;

    public RemoteComponentRuleSettingsServiceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public void deleteWorkspaceOverride(long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRuleSettings getSettings(@Nullable Long workspaceId) {
        try {
            ComponentRuleSettingsRemoteServiceBlockingStub stub =
                ComponentRuleSettingsRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));

            ComponentRuleSettingsRequest.Builder builder = ComponentRuleSettingsRequest.newBuilder();

            if (workspaceId != null) {
                builder.setWorkspaceId(workspaceId);
            }

            ComponentRuleSettingsResponse response = stub.getSettings(builder.build());

            return new ComponentRuleSettings(response.getObserveMode(), response.getApprovalExpiresInHours());
        } catch (RuntimeException exception) {
            log.warn(
                "Could not read component rule settings; falling back to the default (observe mode off)",
                exception);

            return ComponentRuleSettings.DEFAULT;
        }
    }

    @Override
    public Optional<ComponentRuleSettings> fetchWorkspaceOverride(@Nullable Long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRuleSettings saveSettings(ComponentRuleSettings componentRuleSettings, @Nullable Long workspaceId) {
        throw new UnsupportedOperationException();
    }
}
