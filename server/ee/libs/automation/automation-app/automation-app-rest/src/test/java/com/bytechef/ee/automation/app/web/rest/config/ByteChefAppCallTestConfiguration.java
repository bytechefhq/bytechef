/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizerImpl;
import com.bytechef.ee.automation.app.security.ByteChefAppCallRateLimiter;
import com.bytechef.ee.automation.app.web.rest.ByteChefAppCallApiController;
import com.bytechef.ee.automation.security.web.app.AppApiKeySecurityConfigurerContributor;
import com.bytechef.ee.automation.security.web.config.AutomationApiKeySecurityConfigurerContributor;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 */
@Configuration
@EnableConfigurationProperties(ApplicationProperties.class)
@EnableWebSecurity
@Import({
    AppApiKeySecurityConfigurerContributor.class, AutomationApiKeySecurityConfigurerContributor.class,
    ByteChefAppCallApiController.class, ByteChefAppCallAuthorizerImpl.class, ByteChefAppCallRateLimiter.class,
    ByteChefAppCallTestConfiguration.PrincipalController.class, GlobalResponseEntityExceptionHandler.class,
    JacksonConfiguration.class, RememberMeKey.class, SecurityConfiguration.class
})
public class ByteChefAppCallTestConfiguration {

    @Bean
    AuthorizeHttpRequestContributor authorizeHttpRequestContributor() {
        return new AuthorizeHttpRequestContributor() {};
    }

    @Bean
    SpaWebFilterContributor spaWebFilterContributor() {
        return List::of;
    }

    @RestController
    static class PrincipalController {

        @PostMapping("/api/app/v1/principal")
        String getAppPrincipal(Authentication authentication) {
            return getPrincipalClassName(authentication);
        }

        @GetMapping("/api/automation/internal/principal")
        String getSessionPrincipal(Authentication authentication) {
            return getPrincipalClassName(authentication);
        }

        private static String getPrincipalClassName(Authentication authentication) {
            Object principal = Objects.requireNonNull(authentication.getPrincipal());

            Class<?> principalClass = principal.getClass();

            return principalClass.getSimpleName();
        }
    }
}
