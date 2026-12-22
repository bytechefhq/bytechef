/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.grpc;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsRemoteServiceGrpc;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsRequest;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleSettingsResponse;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentRuleSettingsRemoteServiceGrpcServer
    extends ComponentRuleSettingsRemoteServiceGrpc.ComponentRuleSettingsRemoteServiceImplBase {

    private final ComponentRuleSettingsService componentRuleSettingsService;

    @SuppressFBWarnings("EI")
    public ComponentRuleSettingsRemoteServiceGrpcServer(ComponentRuleSettingsService componentRuleSettingsService) {
        this.componentRuleSettingsService = componentRuleSettingsService;
    }

    @Override
    public void getSettings(
        ComponentRuleSettingsRequest request, StreamObserver<ComponentRuleSettingsResponse> responseObserver) {

        ComponentRuleSettings componentRuleSettings = componentRuleSettingsService.getSettings(
            request.hasWorkspaceId() ? request.getWorkspaceId() : null);

        responseObserver.onNext(
            ComponentRuleSettingsResponse.newBuilder()
                .setApprovalExpiresInHours(componentRuleSettings.approvalExpiresInHours())
                .setObserveMode(componentRuleSettings.observeMode())
                .build());
        responseObserver.onCompleted();
    }
}
