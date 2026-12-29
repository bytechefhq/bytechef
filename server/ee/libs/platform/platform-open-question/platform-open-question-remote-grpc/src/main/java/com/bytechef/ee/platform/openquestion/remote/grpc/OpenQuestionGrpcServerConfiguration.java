/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.grpc;

import com.bytechef.platform.openquestion.service.OpenQuestionService;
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
@ConditionalOnClass(name = "com.bytechef.platform.openquestion.service.OpenQuestionServiceImpl")
public class OpenQuestionGrpcServerConfiguration {

    @Bean
    OpenQuestionRemoteServiceGrpcServer openQuestionRemoteServiceGrpcServer(
        OpenQuestionService openQuestionService, ObjectMapper objectMapper) {

        return new OpenQuestionRemoteServiceGrpcServer(
            new OpenQuestionProtoMapper(objectMapper), openQuestionService);
    }
}
