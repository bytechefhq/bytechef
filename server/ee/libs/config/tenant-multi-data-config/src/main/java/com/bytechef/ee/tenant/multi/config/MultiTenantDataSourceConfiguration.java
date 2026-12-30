/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.config;

import com.bytechef.ee.tenant.multi.liquibase.MultiTenantLiquibaseChangelogLoader;
import com.bytechef.ee.tenant.multi.sql.MultiTenantDataSource;
import com.bytechef.message.event.MessageEventPostReceiveProcessor;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class MultiTenantDataSourceConfiguration {

    @Bean
    @Primary
    public DataSource dataSource(DataSourceProperties properties, TenantAccessGuard tenantAccessGuard) {
        final HikariDataSource dataSource = properties.initializeDataSourceBuilder()
            .type(HikariDataSource.class)
            .build();

        if (properties.getName() != null) {
            dataSource.setPoolName(properties.getName());
        }

        return new MultiTenantDataSource(dataSource, tenantAccessGuard);
    }

    @Bean
    MessageEventPostReceiveProcessor inactiveTenantMessageEventPostReceiveProcessor(
        TenantAccessGuard tenantAccessGuard) {

        return messageEvent -> {
            tenantAccessGuard.checkCurrentTenant();

            return messageEvent;
        };
    }

    @Bean
    TenantAccessGuard tenantAccessGuard(ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider) {
        return new TenantAccessGuard(tenantDeletionServiceProvider::getIfAvailable);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.liquibase", name = "enabled", havingValue = "true", matchIfMissing = true)
    MultiTenantLiquibaseChangelogLoader multiTenantLiquibaseChangelogLoader(TenantService tenantService) {
        return new MultiTenantLiquibaseChangelogLoader(tenantService);
    }
}
