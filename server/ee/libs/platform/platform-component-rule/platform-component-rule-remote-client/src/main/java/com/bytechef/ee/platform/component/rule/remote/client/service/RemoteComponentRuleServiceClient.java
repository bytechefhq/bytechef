/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.remote.grpc.ComponentRuleProtoMapper;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleRemoteServiceGrpc;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRuleRemoteServiceGrpc.ComponentRuleRemoteServiceBlockingStub;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.EnabledComponentRulesRequest;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteComponentRuleServiceClient implements ComponentRuleService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final ComponentRuleProtoMapper componentRuleProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteComponentRuleServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.componentRuleProtoMapper = new ComponentRuleProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public List<ComponentRule> getComponentRules() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ComponentRule> getComponentRules(String componentName) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRule getComponentRule(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ComponentRule> getEnabledComponentRules(String componentName, @Nullable Long workspaceId) {
        ComponentRuleRemoteServiceBlockingStub stub = ComponentRuleRemoteServiceGrpc.newBlockingStub(
            grpcChannels.getChannel(CONFIGURATION_APP));

        EnabledComponentRulesRequest.Builder builder = EnabledComponentRulesRequest.newBuilder()
            .setComponentName(componentName);

        if (workspaceId != null) {
            builder.setWorkspaceId(workspaceId);
        }

        return componentRuleProtoMapper.toComponentRules(stub.getEnabledComponentRules(builder.build()));
    }

    @Override
    public ComponentRule saveComponentRule(ComponentRule componentRule) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteComponentRule(long id) {
        throw new UnsupportedOperationException();
    }
}
