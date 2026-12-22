/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.grpc;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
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
@ConditionalOnClass(name = "com.bytechef.ee.platform.ai.usage.service.AiUsageServiceImpl")
public class AiUsageGrpcServerConfiguration {

    @Bean
    AiUsageRemoteServiceGrpcServer aiUsageRemoteServiceGrpcServer(
        AiUsageService aiUsageService, ObjectMapper objectMapper) {

        return new AiUsageRemoteServiceGrpcServer(aiUsageService, new AiUsageProtoMapper(objectMapper));
    }
}
