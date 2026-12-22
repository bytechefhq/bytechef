/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.remote.grpc;

import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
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
@ConditionalOnClass(name = "com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorServiceImpl")
@ConditionalOnEEVersion
public class ApiConnectorGrpcServerConfiguration {

    @Bean
    ApiConnectorRemoteServiceGrpcServer apiConnectorRemoteServiceGrpcServer(
        ApiConnectorService apiConnectorService, ObjectMapper objectMapper) {

        return new ApiConnectorRemoteServiceGrpcServer(
            apiConnectorService, new ApiConnectorProtoMapper(objectMapper));
    }
}
