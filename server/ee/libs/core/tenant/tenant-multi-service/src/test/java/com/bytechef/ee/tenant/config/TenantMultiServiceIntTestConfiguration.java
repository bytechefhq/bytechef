/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.config;

import com.bytechef.liquibase.config.LiquibaseConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

/**
 * Minimal context for tenant-multi-service integration tests: a Postgres-backed {@link javax.sql.DataSource}, the
 * migrations of the {@code public} schema and the module's own beans.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = "com.bytechef.ee.tenant",
    excludeFilters = {
        @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class),
        @Filter(type = FilterType.REGEX, pattern = ".*IntTest\\$.*")
    })
@Configuration
@Import(LiquibaseConfiguration.class)
@ImportAutoConfiguration({
    DataSourceAutoConfiguration.class, LiquibaseAutoConfiguration.class, ServiceConnectionAutoConfiguration.class
})
public class TenantMultiServiceIntTestConfiguration {
}
