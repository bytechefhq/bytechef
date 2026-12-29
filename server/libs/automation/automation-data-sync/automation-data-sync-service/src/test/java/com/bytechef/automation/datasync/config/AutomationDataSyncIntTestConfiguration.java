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

package com.bytechef.automation.datasync.config;

import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.callback.ProjectWorkflowCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwnerContributor;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.security.ProjectWorkflowConnectionAccessResolver;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentServiceImpl;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionServiceImpl;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionImpl;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.EnvironmentServiceImpl;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputServiceImpl;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationServiceImpl;
import com.bytechef.platform.connection.service.ConnectionServiceImpl;
import com.bytechef.platform.scheduler.QuartzTriggerScheduler;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.mockito.Mockito;
import org.quartz.Scheduler;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.automation.datasync")
@EnableAutoConfiguration
@EnableCaching
@Import({
    LiquibaseConfiguration.class, JacksonConfiguration.class, ProjectServiceImpl.class,
    ProjectVisibilityFilter.class,
    ProjectWorkflowServiceImpl.class, ProjectDeploymentServiceImpl.class, ProjectDeploymentWorkflowServiceImpl.class,
    ProjectWorkflowCallback.class, WorkflowTestConfigurationServiceImpl.class, WorkflowNodeTestOutputServiceImpl.class,
    ProjectWorkflowConnectionAccessResolver.class, ConnectionServiceImpl.class, WorkspaceConnectionServiceImpl.class
})
@Configuration
public class AutomationDataSyncIntTestConfiguration {

    public static final long FOREIGN_WORKSPACE_CONNECTION_ID = 99L;
    public static final String OWNED_PROJECT_NAME = "Owned project";
    public static final long STAGING_CONNECTION_ID = 88L;

    private static final Map<Long, String> CONNECTION_COMPONENT_NAMES = Map.of(
        1L, "csvFile", 2L, "postgresql", 3L, "jsonFile", 5L, "csvFile", 77L, "csvFile", 78L, "csvFile",
        STAGING_CONNECTION_ID, "csvFile", FOREIGN_WORKSPACE_CONNECTION_ID, "csvFile");

    @Bean
    SmartInitializingSingleton connectionRowsInitializer(Encryption encryption, JdbcTemplate jdbcTemplate) {
        return () -> CONNECTION_COMPONENT_NAMES.forEach((connectionId, componentName) -> jdbcTemplate.update(
            "INSERT INTO connection (id, name, component_name, environment, connection_version, parameters, " +
                "credential_status, type, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES (?, ?, ?, ?, 1, ?, 0, 0, now(), 'system', now(), 'system', 1) " +
                "ON CONFLICT (id) DO NOTHING",
            connectionId, componentName + "-" + connectionId, componentName, environmentOf(connectionId),
            encryption.encrypt("{}")));
    }

    @Bean
    Encryption encryption() {
        return new EncryptionImpl(() -> "tTB1/UBIbYLuCXVi4PPfzA==");
    }

    @Bean
    ResourceVisibilityResolver resourceVisibilityResolver() {
        return (resourceType, workspaceId, candidates) -> candidates.stream()
            .filter(visibilityRecord -> visibilityRecord.visibility()
                .isAtLeast(ResourceVisibility.WORKSPACE))
            .map(VisibilityRecord::id)
            .collect(Collectors.toSet());
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry() {
        return new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy()));
    }

    @Bean
    WorkspaceConnectionFixture workspaceConnectionFixture(
        WorkspaceConnectionRepository workspaceConnectionRepository,
        WorkspaceConnectionService workspaceConnectionService, WorkspaceRepository workspaceRepository) {

        return new WorkspaceConnectionFixture(
            workspaceConnectionRepository, workspaceConnectionService, workspaceRepository);
    }

    @Bean
    ProjectOwnerContributor projectOwnerContributor() {
        return ProjectOwnerContributor.of(
            ProjectOwner.EMBEDDED_AUTOMATION_PROJECT,
            "%1$s IN (SELECT owned.id FROM project owned WHERE owned.name = '" + OWNED_PROJECT_NAME + "')");
    }

    @Bean
    ProjectCallback projectCallback() {
        return new ProjectCallback();
    }

    @Bean
    TriggerDefinitionService triggerDefinitionService() {
        return Mockito.mock(TriggerDefinitionService.class);
    }

    @Bean
    ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier() {
        return Mockito.mock(ProjectCodeWorkflowInfoSupplier.class);
    }

    @Bean
    ClusterElementDefinitionFacade clusterElementDefinitionFacade() {
        return Mockito.mock(ClusterElementDefinitionFacade.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return Mockito.mock(ClusterElementDefinitionService.class);
    }

    @Bean
    WorkspaceFacade workspaceFacade() {
        return Mockito.mock(WorkspaceFacade.class);
    }

    @Bean
    Evaluator evaluator() {
        return SpelEvaluator.builder()
            .build();
    }

    @Bean
    ComponentDefinitionService componentDefinitionService() {
        return Mockito.mock(ComponentDefinitionService.class);
    }

    @Bean
    ProjectDeploymentFacade projectDeploymentFacade() {
        return Mockito.mock(ProjectDeploymentFacade.class);
    }

    @Bean
    PrincipalJobService principalJobService() {
        return Mockito.mock(PrincipalJobService.class);
    }

    @Bean
    TriggerScheduler triggerScheduler() {
        return new QuartzTriggerScheduler(
            new ApplicationProperties.Coordinator.Trigger.Polling(), Mockito.mock(Scheduler.class));
    }

    @Bean
    JobService jobService() {
        return Mockito.mock(JobService.class);
    }

    @Bean
    EnvironmentService environmentService() {
        return new EnvironmentServiceImpl();
    }

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    WorkflowCacheManager workflowCacheManager() {
        return Mockito.mock(WorkflowCacheManager.class);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @Bean
    ObjectMapper objectMapper() {
        return JsonMapper.builder()
            .build();
    }

    private static int environmentOf(long connectionId) {
        return connectionId == STAGING_CONNECTION_ID ? Environment.STAGING.ordinal()
            : Environment.DEVELOPMENT.ordinal();
    }

    public static class WorkspaceConnectionFixture {

        private final WorkspaceConnectionRepository workspaceConnectionRepository;
        private final WorkspaceConnectionService workspaceConnectionService;
        private final WorkspaceRepository workspaceRepository;

        @SuppressFBWarnings("EI2")
        public WorkspaceConnectionFixture(
            WorkspaceConnectionRepository workspaceConnectionRepository,
            WorkspaceConnectionService workspaceConnectionService, WorkspaceRepository workspaceRepository) {

            this.workspaceConnectionRepository = workspaceConnectionRepository;
            this.workspaceConnectionService = workspaceConnectionService;
            this.workspaceRepository = workspaceRepository;
        }

        public void create(long workspaceId) {
            Workspace foreignWorkspace = workspaceRepository.save(new Workspace("foreign"));

            for (long connectionId : CONNECTION_COMPONENT_NAMES.keySet()) {
                workspaceConnectionService.create(
                    connectionId,
                    connectionId == FOREIGN_WORKSPACE_CONNECTION_ID ? foreignWorkspace.getId() : workspaceId);
            }
        }

        public void deleteAll() {
            workspaceConnectionRepository.deleteAll();
        }
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class AutomationDataSyncIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final Encryption encryption;
        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public AutomationDataSyncIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
            this.encryption = encryption;
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return Arrays.asList(
                new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                new EncryptedStringToMapWrapperConverter(encryption, objectMapper),
                new MapWrapperToStringConverter(objectMapper),
                new StringToMapWrapperConverter(objectMapper));
        }
    }
}
