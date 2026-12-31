/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableAutoConfiguration(
    excludeName = {
        "com.bytechef.automation.configuration.config.AutomationConfigurationJdbcRepositoryConfiguration",
        "com.bytechef.ee.automation.configuration.config.EeAutomationConfigurationJdbcRepositoryConfiguration"
    })
@Import(AiHubJdbcRepositoryConfiguration.class)
@Configuration
public class AiHubIntTestConfiguration {

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    @Configuration
    public static class AiHubIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
