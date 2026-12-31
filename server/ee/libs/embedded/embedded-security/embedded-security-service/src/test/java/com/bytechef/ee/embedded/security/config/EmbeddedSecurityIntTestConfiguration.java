/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.config;

import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.embedded.security.facade.SigningKeyFacadeImpl;
import com.bytechef.ee.embedded.security.facade.TrustedLoginFacadeImpl;
import com.bytechef.ee.embedded.security.service.SigningKeyServiceImpl;
import com.bytechef.ee.embedded.security.service.TrustedLoginServiceImpl;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import java.util.List;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableAutoConfiguration
@EnableMethodSecurity
@Import({
    EmbeddedOwnerContributorsTestConfiguration.class, CurrentUserResolverImpl.class, PermissionServiceImpl.class,
    ProjectServiceImpl.class, SigningKeyFacadeImpl.class, SigningKeyServiceImpl.class, TrustedLoginFacadeImpl.class,
    TrustedLoginServiceImpl.class
})
@Configuration
public class EmbeddedSecurityIntTestConfiguration {

    @Bean
    ApplicationProperties applicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getOauth2()
            .getDiscovery()
            .setAllowedPrivateHosts(List.of("login.example.test"));

        return applicationProperties;
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry() {
        return new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy()));
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class EmbeddedSecurityIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
