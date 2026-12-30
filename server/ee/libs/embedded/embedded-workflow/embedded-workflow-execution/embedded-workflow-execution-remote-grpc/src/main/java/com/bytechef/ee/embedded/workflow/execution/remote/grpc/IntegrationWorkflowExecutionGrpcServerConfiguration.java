/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.grpc;

import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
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
@ConditionalOnClass(
    name = "com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacadeImpl")
@ConditionalOnEEVersion
public class IntegrationWorkflowExecutionGrpcServerConfiguration {

    @Bean
    AppEventDispatchRemoteServiceGrpcServer appEventDispatchRemoteServiceGrpcServer(
        AppEventDispatchFacade appEventDispatchFacade, ObjectMapper objectMapper) {

        return new AppEventDispatchRemoteServiceGrpcServer(
            appEventDispatchFacade, new AppEventDispatchProtoMapper(objectMapper));
    }

    @Bean
    IntegrationWorkflowExecutionRemoteServiceGrpcServer integrationWorkflowExecutionRemoteServiceGrpcServer(
        IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade, ObjectMapper objectMapper) {

        return new IntegrationWorkflowExecutionRemoteServiceGrpcServer(
            integrationWorkflowExecutionFacade, new IntegrationWorkflowExecutionProtoMapper(objectMapper));
    }
}
