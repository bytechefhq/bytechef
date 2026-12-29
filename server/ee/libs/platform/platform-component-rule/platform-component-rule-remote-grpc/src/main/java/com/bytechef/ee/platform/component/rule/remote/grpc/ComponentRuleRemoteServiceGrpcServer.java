/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.grpc;

import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleRemoteServiceGrpc;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRulesResponse;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.EnabledComponentRulesRequest;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentRuleRemoteServiceGrpcServer
    extends ComponentRuleRemoteServiceGrpc.ComponentRuleRemoteServiceImplBase {

    private final ComponentRuleProtoMapper componentRuleProtoMapper;
    private final ComponentRuleService componentRuleService;

    @SuppressFBWarnings("EI")
    public ComponentRuleRemoteServiceGrpcServer(
        ComponentRuleService componentRuleService, ComponentRuleProtoMapper componentRuleProtoMapper) {

        this.componentRuleProtoMapper = componentRuleProtoMapper;
        this.componentRuleService = componentRuleService;
    }

    @Override
    public void getEnabledComponentRules(
        EnabledComponentRulesRequest request, StreamObserver<ComponentRulesResponse> responseObserver) {

        responseObserver.onNext(
            componentRuleProtoMapper.toResponse(
                componentRuleService.getEnabledComponentRules(
                    request.getComponentName(), request.hasWorkspaceId() ? request.getWorkspaceId() : null)));
        responseObserver.onCompleted();
    }
}
