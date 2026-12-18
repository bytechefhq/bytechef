/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.config;

import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacadeImpl;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobServiceImpl;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorServiceImpl;
import com.bytechef.ee.platform.apiconnector.configuration.service.OpenApiSpecificationGenerator;
import com.bytechef.ee.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.ee.platform.apiconnector.file.storage.ApiConnectorFileStorageImpl;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.jackson.config")
@EnableAutoConfiguration
@EnableMethodSecurity
@Import({
    ApiConnectorFacadeImpl.class, ApiConnectorGenerationJobServiceImpl.class, ApiConnectorServiceImpl.class,
    LiquibaseConfiguration.class, OpenApiSpecificationGenerator.class
})
@Configuration
public class ApiConnectorIntTestConfiguration {

    @Bean
    ApiConnectorFileStorage apiConnectorFileStorage(FileStorageService fileStorageService) {
        return new ApiConnectorFileStorageImpl(fileStorageService);
    }

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    FileStorageService fileStorageService() throws IOException {
        Path directoryPath = Files.createTempDirectory("api_connector_int_test");

        return new FilesystemFileStorageService(directoryPath.toString());
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class ApiConnectorIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public ApiConnectorIntTestJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return Arrays.asList(
                new FileEntryToStringConverter(objectMapper), new StringToFileEntryConverter(objectMapper));
        }
    }
}
