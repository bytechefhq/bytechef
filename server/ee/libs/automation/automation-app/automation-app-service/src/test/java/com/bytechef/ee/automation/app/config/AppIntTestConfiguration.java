/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.config;

import com.bytechef.async.config.AsyncConfiguration;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.FileStorage.Provider;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.file.storage.FileStorageServiceRegistry;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableServiceImpl;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacadeImpl;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableRowServiceImpl;
import com.bytechef.platform.data.table.execution.service.DataTableStorageService;
import com.bytechef.platform.data.table.execution.service.DataTableStorageServiceImpl;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacadeImpl;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiterImpl;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.service.DataTableFileServiceImpl;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorageImpl;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicy;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.concurrent.TenantTaskDecorator;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypes;
import org.apache.tika.parser.EmptyParser;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.ObjectMapper;

/**
 * The API collection, connection, connection-definition, context-factory, temp-file-storage, workspace-connection,
 * component-definition, resource-grant, user, workspace-user, project, project-deployment, project-workflow and
 * workflow services, the workspace facade, and the job, job-completion, principal-job, task-execution and
 * task-file-storage collaborators, are stubbed: {@code AppConnectionServiceImpl}, {@code AppFacadeImpl},
 * {@code AppSharingFacadeImpl}, {@code AppPortalFacadeImpl}, {@code AppExecutionFacadeImpl}, {@code AppProxyExecutor},
 * {@code AppCallableWorkflowResolver}, {@code AppApiCollectionResolver} and {@code AppWorkflowExecutionFacadeImpl} need
 * them and their real implementations live in modules this one does not depend on. The app lane is a real executor
 * carrying the same tenant and context-propagation decoration as production (so the request's security context reaches
 * the lane), so a test can prove the tenant reaches it.
 *
 * Repositories are not enabled here: the production {@code AppJdbcRepositoryConfiguration} auto-configuration is gated
 * on an {@code AbstractJdbcConfiguration} bean, which the nested class supplies.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.ee.automation.app")
@EnableAutoConfiguration
@Import({
    JacksonConfiguration.class, LiquibaseConfiguration.class
})
@Configuration
public class AppIntTestConfiguration {

    public static final long MAX_DATA_TABLE_FILE_SIZE_BYTES = 10 * 1024 * 1024;

    @Bean
    ActionDefinitionFacade actionDefinitionFacade() {
        return Mockito.mock(ActionDefinitionFacade.class);
    }

    @Bean
    ApiCollectionEndpointService apiCollectionEndpointService() {
        return Mockito.mock(ApiCollectionEndpointService.class);
    }

    @Bean
    ApiCollectionService apiCollectionService() {
        return Mockito.mock(ApiCollectionService.class);
    }

    @Bean
    ApplicationProperties applicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App.Execution execution = applicationProperties.getApp()
            .getExecution();

        execution.setConcurrencyLimit(10);
        execution.setTimeout(Duration.ofSeconds(2));

        ApplicationProperties.App.WorkflowRun workflow = applicationProperties.getApp()
            .getWorkflow();

        workflow.setDefaultWait(Duration.ofSeconds(30));
        workflow.setMaxWait(Duration.ofSeconds(60));

        ApplicationProperties.App.Chat chat = applicationProperties.getApp()
            .getChat();

        chat.setAnswerTimeLimit(Duration.ofMinutes(10));
        chat.setMaxAnswerLength(200);
        chat.setMaxMessageLength(8000);
        chat.setMaxOpenStreams(5);
        chat.setMaxRunningAnswers(3);
        chat.setMessagesPerDay(200);
        chat.setMessagesPerDayOfApp(2000);
        chat.setMessagesPerMinute(1000);
        chat.setRetentionDays(90);
        chat.setSaveInterval(Duration.ofSeconds(2));

        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File dataTableFile = dataTable.getFile();

        dataTableFile.setMaxSizeBytes(MAX_DATA_TABLE_FILE_SIZE_BYTES);

        ApplicationProperties.FileStorage fileStorage = applicationProperties.getFileStorage();

        fileStorage.setProvider(Provider.JDBC);

        return applicationProperties;
    }

    @Bean
    AuthorityService authorityService() {
        return Mockito.mock(AuthorityService.class);
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings() {
        return AuthorizationServerSettings.builder()
            .build();
    }

    @Bean
    CategoryService categoryService() {
        return Mockito.mock(CategoryService.class);
    }

    @Bean
    ClusterElementDefinitionFacade clusterElementDefinitionFacade() {
        return Mockito.mock(ClusterElementDefinitionFacade.class);
    }

    @Bean
    EnvironmentService environmentService() {
        return Mockito.mock(EnvironmentService.class, Mockito.CALLS_REAL_METHODS);
    }

    @Bean
    AiAgentService aiAgentService() {
        return Mockito.mock(AiAgentService.class);
    }

    @Bean
    AiSkillService aiSkillService() {
        return Mockito.mock(AiSkillService.class);
    }

    @Bean
    ComponentRuleService componentRuleService() {
        return Mockito.mock(ComponentRuleService.class);
    }

    @Bean
    ComponentRuleSettingsService componentRuleSettingsService() {
        return Mockito.mock(ComponentRuleSettingsService.class);
    }

    @Bean
    ComponentDefinitionService componentDefinitionService() {
        return Mockito.mock(ComponentDefinitionService.class);
    }

    @Bean(AsyncConfiguration.APP_CHAT_EXECUTOR)
    SimpleAsyncTaskExecutor appChatExecutor() {
        return newExecutor("app-chat-");
    }

    @Bean(AsyncConfiguration.APP_EXECUTOR)
    SimpleAsyncTaskExecutor appExecutor() {
        return newExecutor("app-");
    }

    private static SimpleAsyncTaskExecutor newExecutor(String threadNamePrefix) {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor(threadNamePrefix);

        TenantTaskDecorator tenantTaskDecorator = new TenantTaskDecorator();
        ContextPropagatingTaskDecorator contextPropagatingTaskDecorator = new ContextPropagatingTaskDecorator();

        executor.setTaskDecorator(
            runnable -> tenantTaskDecorator.decorate(contextPropagatingTaskDecorator.decorate(runnable)));

        return executor;
    }

    @Bean
    DataTableFileContentWriter dataTableFileContentWriter() {
        return new DataTableFileContentWriter(Clock.systemUTC());
    }

    @Bean
    DataTableFileFacade dataTableFileFacade(
        DataTableFileService dataTableFileService, DataTableFileStorage dataTableFileStorage,
        @Qualifier("dataTableFileTika") Tika tika) {

        return new DataTableFileFacadeImpl(dataTableFileService, dataTableFileStorage, tika);
    }

    @Bean
    DataTableFileReadLimiter dataTableFileReadLimiter() {
        return new DataTableFileReadLimiterImpl();
    }

    @Bean
    DataTableFileService dataTableFileService(
        ApplicationEventPublisher applicationEventPublisher, ApplicationProperties applicationProperties,
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileRepository dataTableFileRepository,
        DataTableRepository dataTableRepository) {

        return Mockito.spy(
            new DataTableFileServiceImpl(
                applicationEventPublisher, applicationProperties, dataTableFileColumnRepository,
                dataTableFileRepository, dataTableRepository));
    }

    @Bean
    DataTableFileStorage dataTableFileStorage(FilesystemFileStorageService filesystemFileStorageService) {
        return new DataTableFileStorageImpl(filesystemFileStorageService);
    }

    @Bean(defaultCandidate = false)
    Tika dataTableFileTika() {
        return new Tika(MimeTypes.getDefaultMimeTypes(), EmptyParser.INSTANCE);
    }

    @Bean
    DataTableRowFacade dataTableRowFacade(
        DataTableRowService dataTableRowService, DataTableStorageService dataTableStorageService) {

        return new DataTableRowFacadeImpl(dataTableRowService, dataTableStorageService);
    }

    @Bean
    DataTableRowService dataTableRowService(
        ApplicationEventPublisher applicationEventPublisher,
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
        DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
        JdbcTemplate jdbcTemplate) {

        return new DataTableRowServiceImpl(
            applicationEventPublisher, dataTableFileColumnRepository, dataTableFileService,
            dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
    }

    @Bean
    DataTableService dataTableService(
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
        DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
        JdbcTemplate jdbcTemplate) {

        return new DataTableServiceImpl(
            dataTableFileColumnRepository, dataTableFileService, dataTableLinkColumnRepository, dataTableRepository,
            jdbcTemplate);
    }

    @Bean
    DataTableStorageService dataTableStorageService(
        ApplicationProperties applicationProperties, JdbcTemplate jdbcTemplate,
        PlatformTransactionManager platformTransactionManager) {

        return new DataTableStorageServiceImpl(applicationProperties, jdbcTemplate, platformTransactionManager);
    }

    @Bean
    FileStorageServiceRegistry fileStorageServiceRegistry() {
        return new FileStorageServiceRegistry(List.of(new Base64FileStorageService()));
    }

    @Bean
    FilesystemFileStorageService filesystemFileStorageService(TemporaryFolder temporaryFolder) {
        return Mockito.spy(new FilesystemFileStorageService(String.valueOf(temporaryFolder.path())));
    }

    @Bean
    JobCompletionAwaiter jobCompletionAwaiter() {
        return Mockito.mock(JobCompletionAwaiter.class);
    }

    @Bean
    JobFacade jobFacade() {
        return Mockito.mock(JobFacade.class);
    }

    @Bean
    ApprovalFormFacade approvalFormFacade() {
        return Mockito.mock(ApprovalFormFacade.class);
    }

    @Bean
    ApprovalTaskFacade approvalTaskFacade() {
        return Mockito.mock(ApprovalTaskFacade.class);
    }

    @Bean
    ApprovalTokens approvalTokens() {
        return Mockito.mock(ApprovalTokens.class);
    }

    @Bean
    JobResumeFacade jobResumeFacade() {
        return Mockito.mock(JobResumeFacade.class);
    }

    @Bean
    JobService jobService() {
        return Mockito.mock(JobService.class);
    }

    @Bean
    PrincipalJobFacade principalJobFacade() {
        return Mockito.mock(PrincipalJobFacade.class);
    }

    @Bean
    ProjectOwnershipService projectOwnershipService() {
        return Mockito.mock(ProjectOwnershipService.class);
    }

    @Bean
    TagService tagService() {
        return Mockito.mock(TagService.class);
    }

    @Bean
    TaskExecutionService taskExecutionService() {
        return Mockito.mock(TaskExecutionService.class);
    }

    @Bean
    TaskFileStorage taskFileStorage() {
        return Mockito.mock(TaskFileStorage.class);
    }

    @Bean
    TempFileStorage tempFileStorage() {
        return Mockito.mock(TempFileStorage.class);
    }

    @Bean
    TemporaryFolder temporaryFolder() throws IOException {
        return new TemporaryFolder(Files.createTempDirectory("app-data-table-files"));
    }

    @Bean
    ExternalInvocationRecorder toolExecutionRecorder() {
        return Mockito.mock(ExternalInvocationRecorder.class);
    }

    @Bean
    ConnectionDefinitionService connectionDefinitionService() {
        return Mockito.mock(ConnectionDefinitionService.class);
    }

    @Bean
    ConnectionService connectionService() {
        return Mockito.mock(ConnectionService.class);
    }

    @Bean
    ContextFactory contextFactory() {
        return Mockito.mock(ContextFactory.class);
    }

    @Bean
    ActionDefinitionService actionDefinitionService() {
        return Mockito.mock(ActionDefinitionService.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return Mockito.mock(ClusterElementDefinitionService.class);
    }

    @Bean
    PermissionService permissionService() {
        return Mockito.mock(PermissionService.class);
    }

    @Bean
    WorkspaceConnectionFacade workspaceConnectionFacade() {
        return Mockito.mock(WorkspaceConnectionFacade.class);
    }

    @Bean
    ProjectDeploymentService projectDeploymentService() {
        return Mockito.mock(ProjectDeploymentService.class);
    }

    @Bean
    ProjectDeploymentWorkflowService projectDeploymentWorkflowService() {
        return Mockito.mock(ProjectDeploymentWorkflowService.class);
    }

    @Bean
    ProjectService projectService() {
        return Mockito.mock(ProjectService.class);
    }

    @Bean
    ProjectWorkflowService projectWorkflowService() {
        return Mockito.mock(ProjectWorkflowService.class);
    }

    @Bean
    ResourceGrantService resourceGrantService() {
        return Mockito.mock(ResourceGrantService.class);
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry(
        List<ResourceVisibilityPolicy> resourceVisibilityPolicies) {

        return new ResourceVisibilityPolicyRegistry(resourceVisibilityPolicies);
    }

    @Bean
    ResourceVisibilityResolver resourceVisibilityResolver() {
        return Mockito.mock(ResourceVisibilityResolver.class);
    }

    @Bean
    UserService userService() {
        return Mockito.mock(UserService.class);
    }

    @Bean
    WorkspaceUserService workspaceUserService() {
        return Mockito.mock(WorkspaceUserService.class);
    }

    @Bean
    WorkspaceFacade workspaceFacade() {
        return Mockito.mock(WorkspaceFacade.class);
    }

    @Bean
    WorkspaceConnectionService workspaceConnectionService() {
        return Mockito.mock(WorkspaceConnectionService.class);
    }

    @Bean
    WebhookWorkflowExecutor webhookWorkflowExecutor() {
        return Mockito.mock(WebhookWorkflowExecutor.class);
    }

    @Bean
    WorkflowService workflowService() {
        return Mockito.mock(WorkflowService.class);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class AppIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public AppIntTestJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
        }
    }

    record TemporaryFolder(Path path) implements AutoCloseable {

        @Override
        public void close() throws IOException {
            FileSystemUtils.deleteRecursively(path);
        }
    }
}
