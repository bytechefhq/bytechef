/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.grpc;

import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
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
@ConditionalOnClass(name = "com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionServiceImpl")
@ConditionalOnEEVersion
public class ApiCollectionGrpcServerConfiguration {

    @Bean
    ApiCollectionRemoteServiceGrpcServer apiCollectionRemoteServiceGrpcServer(
        ApiCollectionService apiCollectionService, ObjectMapper objectMapper) {

        return new ApiCollectionRemoteServiceGrpcServer(
            apiCollectionService, new ApiCollectionProtoMapper(objectMapper));
    }

    @Bean
    ApiCollectionEndpointRemoteServiceGrpcServer apiCollectionEndpointRemoteServiceGrpcServer(
        ApiCollectionEndpointService apiCollectionEndpointService, ObjectMapper objectMapper) {

        return new ApiCollectionEndpointRemoteServiceGrpcServer(
            apiCollectionEndpointService, new ApiCollectionEndpointProtoMapper(objectMapper));
    }
}
