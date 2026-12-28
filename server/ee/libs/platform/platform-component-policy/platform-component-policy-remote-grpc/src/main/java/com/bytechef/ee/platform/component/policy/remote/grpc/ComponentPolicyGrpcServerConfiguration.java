/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.remote.grpc;

import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnClass(name = "com.bytechef.ee.platform.component.policy.service.ComponentPolicyServiceImpl")
@ConditionalOnEEVersion
public class ComponentPolicyGrpcServerConfiguration {

    @Bean
    ComponentPolicyRemoteServiceGrpcServer componentPolicyRemoteServiceGrpcServer(
        ComponentPolicyService componentPolicyService) {

        return new ComponentPolicyRemoteServiceGrpcServer(
            componentPolicyService);
    }
}
