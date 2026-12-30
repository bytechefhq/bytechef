/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.security.AppCallRateLimiterImpl;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizerImpl;
import com.bytechef.ee.automation.app.web.rest.ByteChefAppConversationApiController;
import com.bytechef.ee.automation.security.web.app.AppApiKeySecurityConfigurerContributor;
import com.bytechef.ee.automation.security.web.config.AutomationApiKeySecurityConfigurerContributor;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

/**
 * @version ee
 */
@Configuration
@EnableConfigurationProperties(ApplicationProperties.class)
@EnableWebSecurity
@Import({
    AppApiKeySecurityConfigurerContributor.class, AutomationApiKeySecurityConfigurerContributor.class,
    AppCallRateLimiterImpl.class, ByteChefAppCallAuthorizerImpl.class, ByteChefAppConversationApiController.class,
    ByteChefAppCallTestConfiguration.PrincipalController.class, GlobalResponseEntityExceptionHandler.class,
    JacksonConfiguration.class, RememberMeKey.class, SecurityConfiguration.class
})
public class ByteChefAppConversationTestConfiguration {

    @Bean
    AuthorizeHttpRequestContributor authorizeHttpRequestContributor() {
        return new AuthorizeHttpRequestContributor() {};
    }

    @Bean
    SpaWebFilterContributor spaWebFilterContributor() {
        return List::of;
    }
}
