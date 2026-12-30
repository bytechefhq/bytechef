/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.grpc;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnClass(name = "com.bytechef.platform.security.listener.ApiKeyUserDeletionListener")
public class UserEventGrpcServerConfiguration {

    @Bean
    UserEventRemoteServiceGrpcServer userEventRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher, PlatformTransactionManager transactionManager) {

        return new UserEventRemoteServiceGrpcServer(
            applicationEventPublisher, new TransactionTemplate(transactionManager));
    }
}
