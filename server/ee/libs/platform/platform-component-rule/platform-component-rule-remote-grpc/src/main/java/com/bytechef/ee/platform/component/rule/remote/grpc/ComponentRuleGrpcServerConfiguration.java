/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.grpc;

import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnClass(name = "com.bytechef.ee.platform.component.rule.service.ComponentRuleServiceImpl")
public class ComponentRuleGrpcServerConfiguration {

    @Bean
    ComponentRuleRemoteServiceGrpcServer componentRuleRemoteServiceGrpcServer(
        ComponentRuleService componentRuleService, ObjectMapper objectMapper) {

        return new ComponentRuleRemoteServiceGrpcServer(
            componentRuleService, new ComponentRuleProtoMapper(objectMapper));
    }

    @Bean
    ComponentRuleSettingsRemoteServiceGrpcServer componentRuleSettingsRemoteServiceGrpcServer(
        ComponentRuleSettingsService componentRuleSettingsService) {

        return new ComponentRuleSettingsRemoteServiceGrpcServer(componentRuleSettingsService);
    }
}
