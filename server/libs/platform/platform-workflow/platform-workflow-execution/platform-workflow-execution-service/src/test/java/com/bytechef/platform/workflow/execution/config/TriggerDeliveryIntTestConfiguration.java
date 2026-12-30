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

package com.bytechef.platform.workflow.execution.config;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.jdbc.converter.StringToWebhooksConverter;
import com.bytechef.atlas.execution.repository.jdbc.converter.WebhooksToStringConverter;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.commons.data.jdbc.converter.ExecutionErrorToStringConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToExecutionErrorConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.StringToTypedValueConverter;
import com.bytechef.commons.data.jdbc.converter.TypedValueToStringConverter;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.file.storage.TriggerFileStorageImpl;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryJobFacadeImpl;
import com.bytechef.platform.workflow.execution.repository.converter.JobResumeIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToJobResumeIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowExecutionIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowTriggerConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowExecutionIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowTriggerToStringConverter;
import com.bytechef.platform.workflow.execution.service.PrincipalJobServiceImpl;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryServiceImpl;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionServiceImpl;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@Configuration
@EnableAutoConfiguration
@Import({
    ContextServiceImpl.class, JacksonConfiguration.class, JobResumeFacadeImpl.class, JobPrincipalAccessorRegistry.class,
    LiquibaseConfiguration.class, PrincipalJobFacadeImpl.class, PrincipalJobServiceImpl.class,
    TaskExecutionServiceImpl.class, TriggerDeliveryFacadeImpl.class, TriggerDeliveryIntTestFixture.class,
    TriggerDeliveryJobFacadeImpl.class, TriggerDeliveryServiceImpl.class, TriggerExecutionServiceImpl.class
})
public class TriggerDeliveryIntTestConfiguration {

    @Bean
    FileStorageService fileStorageService() throws IOException {
        Path baseDirPath = Files.createTempDirectory("trigger_delivery");

        return new FilesystemFileStorageService(baseDirPath.toString());
    }

    @Bean
    JobFacade jobFacade(
        ApplicationEventPublisher eventPublisher, ContextService contextService, JobService jobService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage, WorkflowService workflowService) {

        return new JobFacadeImpl(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);
    }

    @Bean
    JobPrincipalAccessor jobPrincipalAccessor() {
        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);

        when(jobPrincipalAccessor.getType()).thenReturn(PlatformType.AUTOMATION);
        when(jobPrincipalAccessor.getWorkflowId(anyLong(), anyString())).thenReturn("workflow-1");
        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString())).thenReturn(true);
        doReturn(Map.of("region", "eu"))
            .when(jobPrincipalAccessor)
            .getInputMap(anyLong(), anyString());
        doReturn(Map.of("projectVersion", 3))
            .when(jobPrincipalAccessor)
            .getMetadataMap(anyLong());

        return jobPrincipalAccessor;
    }

    @Bean
    JobService jobService(JobRepository jobRepository) {
        return new JobServiceImpl(jobRepository);
    }

    @Bean
    TaskFileStorage taskFileStorage(FileStorageService fileStorageService) {
        return new TaskFileStorageImpl(fileStorageService);
    }

    @Bean
    TaskStateFacade taskStateFacade() {
        return mock(TaskStateFacade.class);
    }

    @Bean
    TempFileStorage tempFileStorage() {
        return mock(TempFileStorage.class);
    }

    @Bean
    TriggerFileStorage triggerFileStorage(FileStorageService fileStorageService) {
        return new TriggerFileStorageImpl(fileStorageService);
    }

    @Bean
    WorkflowService workflowService() {
        WorkflowService workflowService = mock(WorkflowService.class);

        when(workflowService.getWorkflow("workflow-1")).thenReturn(
            new Workflow("workflow-1", "{\"label\": \"Workflow\", \"tasks\": []}", Workflow.Format.JSON));

        return workflowService;
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class TriggerDeliveryIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public TriggerDeliveryIntTestJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new ExecutionErrorToStringConverter(objectMapper),
                new FileEntryToStringConverter(objectMapper),
                new JobResumeIdToStringConverter(),
                new MapWrapperToStringConverter(objectMapper),
                new StringToExecutionErrorConverter(objectMapper),
                new StringToFileEntryConverter(objectMapper),
                new StringToJobResumeIdConverter(),
                new StringToMapWrapperConverter(objectMapper),
                new StringToTypedValueConverter(objectMapper),
                new StringToWebhooksConverter(objectMapper),
                new StringToWorkflowExecutionIdConverter(),
                new StringToWorkflowTaskConverter(objectMapper),
                new StringToWorkflowTriggerConverter(objectMapper),
                new TypedValueToStringConverter(objectMapper),
                new WebhooksToStringConverter(objectMapper),
                new WorkflowExecutionIdToStringConverter(),
                new WorkflowTaskToStringConverter(objectMapper),
                new WorkflowTriggerToStringConverter(objectMapper));
        }
    }
}
