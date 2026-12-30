/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security.config;

import com.bytechef.ee.tenant.multi.security.MultiTenantUserDetailsService;
import com.bytechef.ee.tenant.multi.security.web.authentication.MultiTenantAuthenticationFailureHandler;
import com.bytechef.ee.tenant.multi.security.web.authentication.MultiTenantAuthenticationSuccessHandler;
import com.bytechef.ee.tenant.multi.security.web.filter.InactiveTenantFilter;
import com.bytechef.ee.tenant.multi.security.web.filter.MultiTenantInternalFilter;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.web.config.TwoFactorAuthenticationCustomizer;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class MultiTenantSecurityConfiguration {

    /**
     * The default of the {@code spring.security.filter.order} property.
     */
    private static final int SPRING_SECURITY_FILTER_ORDER = -100;

    @Bean
    @ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
    MultiTenantAuthenticationFailureHandler multiTenantAuthenticationFailureHandler() {
        return new MultiTenantAuthenticationFailureHandler();
    }

    @Bean
    @ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
    MultiTenantAuthenticationSuccessHandler multiTenantAuthenticationSuccessHandler(
        RememberMeServices rememberMeServices, TenantService tenantService,
        ObjectProvider<TwoFactorAuthenticationCustomizer> twoFactorAuthenticationCustomizerProvider) {

        return new MultiTenantAuthenticationSuccessHandler(rememberMeServices, tenantService,
            twoFactorAuthenticationCustomizerProvider);
    }

    @Bean
    FilterRegistrationBean<InactiveTenantFilter> inactiveTenantFilterRegistrationBean(
        ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider) {

        FilterRegistrationBean<InactiveTenantFilter> filterRegistrationBean = new FilterRegistrationBean<>(
            new InactiveTenantFilter(tenantDeletionServiceProvider));

        filterRegistrationBean.setOrder(SPRING_SECURITY_FILTER_ORDER - 1);

        return filterRegistrationBean;
    }

    @Bean
    MultiTenantInternalFilter multiTenantInternalFilter() {
        return new MultiTenantInternalFilter();
    }

    @Bean("userDetailsService")
    @ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
    MultiTenantUserDetailsService multiTenantUserDetailsService(
        AuthorityService authorityService, TenantService tenantService) {

        return new MultiTenantUserDetailsService(authorityService, tenantService);
    }
}
