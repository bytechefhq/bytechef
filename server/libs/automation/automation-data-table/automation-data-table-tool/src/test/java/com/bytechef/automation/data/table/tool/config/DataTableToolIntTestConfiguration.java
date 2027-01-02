/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.data.table.tool.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = {
    "com.bytechef.automation.data.table.configuration", "com.bytechef.platform.data.table"
})
@EnableAutoConfiguration
@EnableConfigurationProperties(ApplicationProperties.class)
@Import(LiquibaseConfiguration.class)
@Configuration
public class DataTableToolIntTestConfiguration {

    @Bean
    DataTableFileStorage dataTableFileStorage() {
        return mock(DataTableFileStorage.class);
    }

    @Bean
    JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry() {
        return mock(JobPrincipalAccessorRegistry.class);
    }

    @Bean
    ProjectService projectService() {
        return mock(ProjectService.class);
    }

    @Bean
    ProjectWorkflowService projectWorkflowService() {
        return mock(ProjectWorkflowService.class);
    }

    @Bean
    TagService tagService() {
        return mock(TagService.class);
    }

    @Bean
    TenantService tenantService() {
        return mock(TenantService.class);
    }

    @Bean
    WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade() {
        return mock(WorkflowNodeTestOutputFacade.class);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class DataTableToolIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
