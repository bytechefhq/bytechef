/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.grpc;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.remote.grpc.proto.ComponentRulesResponse;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.google.protobuf.ByteString;
import java.util.List;
import java.util.Objects;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentRuleProtoMapper {

    private static final TypeReference<ComponentRule> COMPONENT_RULE_TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public ComponentRuleProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public List<ComponentRule> toComponentRules(ComponentRulesResponse componentRulesResponse) {
        List<ByteString> componentRulesList = componentRulesResponse.getComponentRulesList();

        return componentRulesList.stream()
            .map(bytes -> Objects.requireNonNull(jsonBytes.read(bytes, COMPONENT_RULE_TYPE_REFERENCE)))
            .toList();
    }

    public ComponentRulesResponse toResponse(List<ComponentRule> componentRules) {
        return ComponentRulesResponse.newBuilder()
            .addAllComponentRules(
                componentRules.stream()
                    .map(jsonBytes::write)
                    .toList())
            .build();
    }
}
