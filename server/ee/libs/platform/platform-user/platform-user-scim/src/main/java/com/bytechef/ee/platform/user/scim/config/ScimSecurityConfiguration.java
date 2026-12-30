/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.config;

import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.web.filter.ScimBearerTokenAuthenticationFilter;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.tenant.service.TenantService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * Security configuration for the SCIM 2.0 module. Registers the Bearer token authentication filter.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnScim
class ScimSecurityConfiguration {

    @Bean
    SecurityConfigurerContributor scimSecurityConfigurerContributor(
        IdentityProviderService identityProviderService, TenantService tenantService) {

        ScimBearerTokenAuthenticationFilter scimBearerTokenAuthenticationFilter =
            new ScimBearerTokenAuthenticationFilter(identityProviderService, tenantService);

        return new SecurityConfigurerContributor() {

            @Override
            @SuppressWarnings("unchecked")
            public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>>
                T getSecurityConfigurerAdapter() {

                return (T) new ScimHttpConfigurer(scimBearerTokenAuthenticationFilter);
            }
        };
    }
}
