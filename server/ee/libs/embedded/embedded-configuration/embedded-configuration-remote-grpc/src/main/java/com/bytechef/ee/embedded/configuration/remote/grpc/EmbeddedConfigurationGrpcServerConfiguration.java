/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import static com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionEventRemoteServiceGrpcServer.TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE;

import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ConnectedUserWorkflowCopyResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.TriggerSubscriptionFacade;
import com.bytechef.ee.embedded.configuration.service.AppEventService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnClass(name = "com.bytechef.ee.embedded.configuration.service.IntegrationServiceImpl")
public class EmbeddedConfigurationGrpcServerConfiguration {

    @Bean
    AppEventRemoteServiceGrpcServer appEventRemoteServiceGrpcServer(
        AppEventService appEventService, EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new AppEventRemoteServiceGrpcServer(appEventService, embeddedConfigurationProtoMapper);
    }

    @Bean
    AutomationProjectFacadeRemoteServiceGrpcServer automationProjectFacadeRemoteServiceGrpcServer(
        AutomationProjectFacade automationProjectFacade,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new AutomationProjectFacadeRemoteServiceGrpcServer(automationProjectFacade,
            embeddedConfigurationProtoMapper);
    }

    @Bean
    ConnectedUserProjectDeploymentResolverRemoteServiceGrpcServer
        connectedUserProjectDeploymentResolverRemoteServiceGrpcServer(
            ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver) {

        return new ConnectedUserProjectDeploymentResolverRemoteServiceGrpcServer(
            connectedUserProjectDeploymentResolver);
    }

    @Bean
    ConnectedUserProjectFacadeRemoteServiceGrpcServer connectedUserProjectFacadeRemoteServiceGrpcServer(
        ConnectedUserProjectFacade connectedUserProjectFacade) {

        return new ConnectedUserProjectFacadeRemoteServiceGrpcServer(connectedUserProjectFacade);
    }

    @Bean
    ConnectedUserRunResolverRemoteServiceGrpcServer connectedUserRunResolverRemoteServiceGrpcServer(
        ConnectedUserRunResolver connectedUserRunResolver) {

        return new ConnectedUserRunResolverRemoteServiceGrpcServer(connectedUserRunResolver);
    }

    @Bean
    ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer
        connectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer(
            ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade) {

        return new ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer(connectedUserWorkflowReferenceFacade);
    }

    @Bean
    ConnectedUserWorkflowCopyResolverRemoteServiceGrpcServer connectedUserWorkflowCopyResolverRemoteServiceGrpcServer(
        ConnectedUserWorkflowCopyResolver connectedUserWorkflowCopyResolver) {

        return new ConnectedUserWorkflowCopyResolverRemoteServiceGrpcServer(connectedUserWorkflowCopyResolver);
    }

    @Bean
    EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper(ObjectMapper objectMapper) {
        return new EmbeddedConfigurationProtoMapper(objectMapper);
    }

    @Bean
    IntegrationInstanceConfigurationRemoteServiceGrpcServer integrationInstanceConfigurationRemoteServiceGrpcServer(
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationInstanceConfigurationRemoteServiceGrpcServer(integrationInstanceConfigurationService,
            embeddedConfigurationProtoMapper);
    }

    @Bean
    IntegrationInstanceConfigurationWorkflowRemoteServiceGrpcServer
        integrationInstanceConfigurationWorkflowRemoteServiceGrpcServer(
            IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
            EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationInstanceConfigurationWorkflowRemoteServiceGrpcServer(
            integrationInstanceConfigurationWorkflowService, embeddedConfigurationProtoMapper);
    }

    @Bean
    IntegrationInstanceRemoteServiceGrpcServer integrationInstanceRemoteServiceGrpcServer(
        IntegrationInstanceService integrationInstanceService,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationInstanceRemoteServiceGrpcServer(
            integrationInstanceService, embeddedConfigurationProtoMapper);
    }

    @Bean
    IntegrationInstanceWorkflowRemoteServiceGrpcServer integrationInstanceWorkflowRemoteServiceGrpcServer(
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationInstanceWorkflowRemoteServiceGrpcServer(integrationInstanceWorkflowService,
            embeddedConfigurationProtoMapper);
    }

    @Bean
    IntegrationRemoteServiceGrpcServer integrationRemoteServiceGrpcServer(
        IntegrationService integrationService, EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationRemoteServiceGrpcServer(integrationService, embeddedConfigurationProtoMapper);
    }

    @Bean
    ConnectedUserProjectRemoteServiceGrpcServer connectedUserProjectRemoteServiceGrpcServer(
        ConnectedUserProjectService connectedUserProjectService) {

        return new ConnectedUserProjectRemoteServiceGrpcServer(connectedUserProjectService);
    }

    @Bean
    IntegrationWorkflowFacadeRemoteServiceGrpcServer integrationWorkflowFacadeRemoteServiceGrpcServer(
        IntegrationWorkflowFacade integrationWorkflowFacade,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationWorkflowFacadeRemoteServiceGrpcServer(
            integrationWorkflowFacade, embeddedConfigurationProtoMapper);
    }

    @Bean
    IntegrationWorkflowRemoteServiceGrpcServer integrationWorkflowRemoteServiceGrpcServer(
        IntegrationWorkflowService integrationWorkflowService,
        EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper) {

        return new IntegrationWorkflowRemoteServiceGrpcServer(
            integrationWorkflowService, embeddedConfigurationProtoMapper);
    }

    @Bean
    TriggerSubscriptionEventRemoteServiceGrpcServer triggerSubscriptionEventRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher, ObjectMapper objectMapper,
        @Qualifier(TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE) TaskHandler<?> triggerSubscriptionDeliveryTaskHandler) {

        return new TriggerSubscriptionEventRemoteServiceGrpcServer(
            applicationEventPublisher, triggerSubscriptionDeliveryTaskHandler,
            new TriggerSubscriptionProtoMapper(objectMapper));
    }

    @Bean
    TriggerSubscriptionFacadeRemoteServiceGrpcServer triggerSubscriptionFacadeRemoteServiceGrpcServer(
        ObjectMapper objectMapper, TriggerSubscriptionFacade triggerSubscriptionFacade) {

        return new TriggerSubscriptionFacadeRemoteServiceGrpcServer(
            triggerSubscriptionFacade, new TriggerSubscriptionProtoMapper(objectMapper));
    }
}
