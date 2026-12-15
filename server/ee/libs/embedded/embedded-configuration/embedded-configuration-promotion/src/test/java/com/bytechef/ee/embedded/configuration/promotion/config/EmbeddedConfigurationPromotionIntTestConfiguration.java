/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.promotion.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.ee.automation.configuration.promotion.deployment.RequiredConnectionFinder;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.config.EmbeddedOwnerContributorConfiguration;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.notification.delivery.WebhookDeliveryService;
import java.util.concurrent.Executor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.commons.util", "com.bytechef.ee.embedded.configuration", "com.bytechef.encryption",
        "com.bytechef.jackson.config", "com.bytechef.platform.category",
        "com.bytechef.platform.configuration.workflow.diff",
        "com.bytechef.platform.connection",
        "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = EmbeddedOwnerContributorConfiguration.class))
@EnableAutoConfiguration
@Import({
    AutomationMethodSecurityConfiguration.class, RequiredConnectionFinder.class
})
@Configuration
public class EmbeddedConfigurationPromotionIntTestConfiguration {

    @Bean
    ExternalInvocationRecorder externalInvocationRecorder() {
        return mock(ExternalInvocationRecorder.class);
    }

    @Bean("webhookDeliveryExecutor")
    Executor webhookDeliveryExecutor() {
        return new SyncTaskExecutor();
    }

    @Bean
    PropertyService propertyService() {
        return mock(PropertyService.class);
    }

    @Bean
    WebhookDeliveryService webhookDeliveryService() {
        return mock(WebhookDeliveryService.class);
    }

    @Import(PromotionIntTestConfiguration.class)
    static class SharedPromotionIntTestConfiguration {
    }
}
