/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.web.graphql.A2aServerGraphQlController;
import com.bytechef.commons.data.jdbc.wrapper.EncryptedMapWrapper;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.user.remote.client.service.RemoteUserServiceClient;
import com.bytechef.ee.platform.user.remote.grpc.UserEventRemoteServiceGrpcServer;
import com.bytechef.ee.platform.user.remote.grpc.UserRemoteServiceGrpcServer;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingResponse;
import com.bytechef.ee.remote.grpc.interceptor.ServiceTokenServerInterceptor;
import com.bytechef.file.storage.FileStorageServiceRegistry;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.validator.web.graphql.WorkflowValidatorGraphQlController;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.config.testcontainers.RabbitMqContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.AuditEventRepository;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ConfigurationApplication.class, properties = {
        "bytechef.mail.host=mailpit", "bytechef.mail.port=1025"
    })
@Import({
    PostgreSQLContainerConfiguration.class, RedisContainerConfiguration.class
})
public class ConfigurationApplicationIntTest {

    @Autowired
    private List<CredentialStore> credentialStores;

    @Autowired
    private ObjectProvider<AuditEventRepository> auditEventRepositoryProvider;

    private static final UserService GATEWAY_USER_SERVICE = mock(UserService.class);

    private static Server gatewayServer;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserEventRemoteServiceGrpcServer userEventRemoteServiceGrpcServer;

    @Autowired
    private UserService userService;

    @AfterAll
    static void afterAll() {
        gatewayServer.shutdownNow();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        try {
            gatewayServer = NettyServerBuilder.forPort(0)
                .addService(
                    ServerInterceptors.intercept(
                        new UserRemoteServiceGrpcServer(GATEWAY_USER_SERVICE),
                        new ServiceTokenServerInterceptor("test-service-token")))
                .build()
                .start();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        registry.add(
            "bytechef.remote.grpc.targets.api-gateway-app", () -> "localhost:" + gatewayServer.getPort());
    }

    @Test
    void testManagementAndAutomationMcpServersAreProtected() {
        List<String> scopes = applicationContext.getBeansOfType(McpEndpoint.class)
            .values()
            .stream()
            .map(McpEndpoint::getScope)
            .toList();

        assertThat(scopes).containsExactlyInAnyOrder("mcp:automation", "mcp:management");
    }

    @Test
    void testWorkflowExecutionsAreReadFromExecutionApp() throws ClassNotFoundException {
        Object projectWorkflowExecutionFacade = applicationContext.getBean(
            Class.forName("com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade"));

        assertThat(AopUtils.getTargetClass(projectWorkflowExecutionFacade)
            .getName()).isEqualTo(
                "com.bytechef.ee.automation.workflow.execution.remote.client.facade."
                    + "RemoteProjectWorkflowExecutionFacadeClient");
    }

    @Test
    void testAiSkillsAreServedToOtherApps() {
        assertThat(applicationContext.containsBean("aiSkillFacadeRemoteServiceGrpcServer")).isTrue();
        assertThat(applicationContext.getBean(AiSkillFacade.class)
            .getClass()
            .getName()).doesNotContain("Remote");
    }

    @Test
    void testExternalInvocationsAreSentToExecutionApp() {
        assertThat(
            applicationContext.containsBean("remoteExternalInvocationEventListener")).isTrue();
    }

    @Test
    void testDataStorageIsReadFromExecutionApp() throws ClassNotFoundException {
        Class<?> dataStorageClass = Class.forName("com.bytechef.platform.data.storage.DataStorage");

        assertThat(applicationContext.getBeanNamesForType(dataStorageClass)).hasSize(1);

        Object jdbcDataStorageService = applicationContext.getBean(
            Class.forName("com.bytechef.platform.data.storage.jdbc.service.JdbcDataStorageService"));

        assertThat(AopUtils.getTargetClass(jdbcDataStorageService)
            .getName()).isEqualTo(
                "com.bytechef.ee.platform.data.storage.db.remote.client.service.RemoteJdbcDataStorageServiceClient");
    }

    @Test
    void testJobCompletionIsAwaitedThroughTheMessageBroker() throws ClassNotFoundException {
        Object jobCompletionAwaiter = applicationContext.getBean(
            Class.forName("com.bytechef.platform.workflow.execution.JobCompletionAwaiter"));

        assertThat(AopUtils.getTargetClass(jobCompletionAwaiter)
            .getName()).isEqualTo("com.bytechef.platform.webhook.executor.JobCompletionAwaiterImpl");
    }

    @Test
    void testAuditEventsAreSentToExecutionApp() {
        AuditEventRepository auditEventRepository = auditEventRepositoryProvider.getIfAvailable();

        assertThat(auditEventRepository).isNotNull();

        Class<?> auditEventRepositoryClass = AopUtils.getTargetClass(auditEventRepository);

        assertThat(auditEventRepositoryClass.getName()).isEqualTo(
            "com.bytechef.ee.platform.audit.remote.client.RemoteAuditEventRepositoryClient");
    }

    @Test
    void testCopilotIsServed() {
        assertThat(applicationContext.containsBean("copilotApiController")).isTrue();
        assertThat(applicationContext.containsBean("connectedUserCopilotApiController")).isTrue();
        assertThat(applicationContext.containsBean("propertyCopilotGraphQlController")).isTrue();
        assertThat(applicationContext.containsBean("workflowDescriptionCopilotGraphQlController")).isTrue();
        assertThat(applicationContext.containsBean("automationProjectCopilotWorkflowAccessAuthorizer")).isTrue();
        assertThat(applicationContext.containsBean("integrationCopilotWorkflowAccessAuthorizer")).isTrue();
        assertThat(applicationContext.containsBean("projectCopilotWorkflowAccessAuthorizer")).isTrue();
    }

    @Test
    void testAuditEventsQueryIsServed() {
        assertThat(applicationContext.containsBean("auditEventGraphQlController")).isTrue();
    }

    @Test
    void testDataTableTriggersCanReadTheStateOfAutomationAndEmbeddedWorkflows() {
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = applicationContext.getBean(
            JobPrincipalAccessorRegistry.class);

        assertThat(jobPrincipalAccessorRegistry.fetchJobPrincipalAccessor(PlatformType.AUTOMATION)).isPresent();
        assertThat(jobPrincipalAccessorRegistry.fetchJobPrincipalAccessor(PlatformType.EMBEDDED)).isPresent();
    }

    @Test
    void testKnowledgeBaseGrpcServiceIsNotServedWhileKnowledgeBaseIsDisabled() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).isNotEmpty()
            .doesNotContain("bytechef.platform.knowledgebase.remote.v1.KnowledgeBaseRemoteService");
    }

    @Test
    void testDataTablesQueryIsServed() {
        assertThat(applicationContext.containsBean("dataTableGraphQlController")).isTrue();
    }

    @Test
    void testDataSyncsQueryIsServed() {
        assertThat(applicationContext.containsBean("dataSyncGraphQlController")).isTrue();
    }

    @Test
    void testValidateWorkflowQueryIsServed() {
        assertThat(applicationContext.getBeanNamesForType(WorkflowValidatorGraphQlController.class)).hasSize(1);
    }

    @Test
    void testContextLoads() {
        assertThat(credentialStores).extracting(CredentialStore::getType)
            .containsExactly(CredentialStoreType.DATABASE);
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=aws-secrets-manager",
            "spring.cloud.aws.region.static=us-east-1"
        })
    class AwsSecretsManager {

        @Autowired
        private List<CredentialStore> awsSecretsManagerCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(awsSecretsManagerCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.AWS_SECRETS_MANAGER, CredentialStoreType.DATABASE);
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=hashicorp-vault",
            "bytechef.credential-store.hashicorp-vault.token=test-token",
            "bytechef.credential-store.hashicorp-vault.uri=http://localhost:8200"
        })
    class HashiCorpVault {

        @Autowired
        private List<CredentialStore> hashiCorpVaultCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(hashiCorpVaultCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.DATABASE, CredentialStoreType.HASHICORP_VAULT);
        }
    }

    @Test
    void testA2aServersAreServed() {
        assertThat(applicationContext.containsBean("a2AServerController")).isTrue();
        assertThat(applicationContext.getBeanNamesForType(A2aServerGraphQlController.class)).hasSize(1);
    }

    @Test
    void testSharedAndAppConfigurationLoad() {
        assertThat(environment.getProperty("spring.task.execution.thread-name-prefix"))
            .isEqualTo("configuration-app-task-");
        assertThat(environment.getProperty("docs.documentation-url")).isEqualTo("https://docs.bytechef.io");
    }

    @Test
    void testMailUsesBytechefMailSettings() {
        assertThat(environment.getProperty("spring.mail.host")).isEqualTo("mailpit");
        assertThat(environment.getProperty("spring.mail.port")).isEqualTo("1025");
    }

    @Test
    void testJdbcConvertsEncryptedMaps() {
        JdbcCustomConversions jdbcCustomConversions = applicationContext.getBean(JdbcCustomConversions.class);

        assertThat(jdbcCustomConversions.hasCustomWriteTarget(EncryptedMapWrapper.class)).isTrue();
        assertThat(jdbcCustomConversions.hasCustomReadTarget(String.class, EncryptedMapWrapper.class)).isTrue();
    }

    @Test
    void testJdbcConvertsFileEntries() {
        JdbcCustomConversions jdbcCustomConversions = applicationContext.getBean(JdbcCustomConversions.class);

        assertThat(jdbcCustomConversions.hasCustomWriteTarget(FileEntry.class)).isTrue();
        assertThat(jdbcCustomConversions.hasCustomReadTarget(String.class, FileEntry.class)).isTrue();
    }

    @Test
    void testApiKeyAndConnectedUserGrpcServicesAreServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.embedded.connected.user.remote.v1.ConnectedUserRemoteService",
            "bytechef.embedded.security.remote.v1.JwtTokenRemoteService",
            "bytechef.embedded.security.remote.v1.SigningKeyRemoteService",
            "bytechef.platform.security.remote.v1.ApiKeyRemoteService",
            "bytechef.platform.user.remote.v1.UserEventRemoteService");
        assertThat(serviceNames).doesNotContain(
            "bytechef.platform.user.remote.v1.UserRemoteService",
            "bytechef.platform.component.remote.v1.ComponentDefinitionRemoteService",
            "bytechef.platform.workflow.task.dispatcher.remote.v1.TaskDispatcherDefinitionRemoteService");
    }

    @Test
    void testConfigurationGrpcServicesAreServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.automation.configuration.remote.v1.ChildJobPrincipalFactoryRemoteService",
            "bytechef.automation.task.remote.v1.ApprovalTaskFacadeRemoteService",
            "bytechef.automation.configuration.remote.v1.PermissionRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectFacadeRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectDeploymentRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectDeploymentWorkflowRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectWorkflowRemoteService",
            "bytechef.automation.configuration.remote.v1.SubflowResolverRemoteService",
            "bytechef.embedded.configuration.remote.v1.AppEventRemoteService",
            "bytechef.embedded.configuration.remote.v1.AutomationProjectFacadeRemoteService",
            "bytechef.embedded.configuration.remote.v1.ConnectedUserProjectDeploymentResolverRemoteService",
            "bytechef.embedded.configuration.remote.v1.ConnectedUserProjectFacadeRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationInstanceConfigurationRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationInstanceConfigurationWorkflowRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationInstanceRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationInstanceWorkflowRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationWorkflowFacadeRemoteService",
            "bytechef.embedded.configuration.remote.v1.IntegrationWorkflowRemoteService",
            "bytechef.platform.configuration.remote.v1.ComponentConnectionFacadeRemoteService",
            "bytechef.platform.configuration.remote.v1.WorkflowRemoteService",
            "bytechef.platform.configuration.remote.v1.WorkflowTestConfigurationRemoteService",
            "bytechef.platform.notification.remote.v1.NotificationRemoteService",
            "bytechef.platform.data.table.remote.v1.DataTableRemoteService",
            "bytechef.platform.codeworkflow.configuration.remote.v1.CodeWorkflowContainerRemoteService");
        assertThat(serviceNames).doesNotContain(
            "bytechef.atlas.execution.remote.v1.JobRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.TriggerExecutionRemoteService");
    }

    @Test
    void testCodeWorkflowFilesAreStoredWithEveryFileStorageProvider() {
        FileStorageServiceRegistry fileStorageServiceRegistry = applicationContext.getBean(
            FileStorageServiceRegistry.class);

        assertThat(fileStorageServiceRegistry.getFileStorageService("FILESYSTEM")).isNotNull();
        assertThat(fileStorageServiceRegistry.getFileStorageService("JDBC")).isNotNull();

        CodeWorkflowFileStorage codeWorkflowFileStorage = applicationContext.getBean(CodeWorkflowFileStorage.class);

        FileEntry fileEntry = codeWorkflowFileStorage.storeCodeWorkflowFile(
            "workflows.js", "({name: 'test'})".getBytes(StandardCharsets.UTF_8));

        assertThat(fileEntry.getName()).isEqualTo("workflows.js");
    }

    @Test
    void testCodeWorkflowProjectDeployEndpointIsServed() {
        RequestMappingHandlerMapping requestMappingHandlerMapping = applicationContext.getBean(
            "requestMappingHandlerMapping", RequestMappingHandlerMapping.class);

        List<String> patterns = requestMappingHandlerMapping.getHandlerMethods()
            .keySet()
            .stream()
            .flatMap(requestMappingInfo -> requestMappingInfo.getPatternValues()
                .stream())
            .toList();

        assertThat(patterns).contains("/api/automation/v1/projects/deploy");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAUserDeletedInTheGatewayLosesTheirKeysAndMemberships() {
        jdbcTemplate.update(
            "INSERT INTO api_key (name, secret_key, environment, type, user_id, created_date, created_by, " +
                "last_modified_date, last_modified_by) " +
                "VALUES ('key', 'secret', 0, 0, 77, now(), 'system', now(), 'system')");
        jdbcTemplate.update(
            "INSERT INTO workspace_user (user_id, workspace_id, workspace_role, created_date, created_by, " +
                "last_modified_date, last_modified_by, version) " +
                "VALUES (77, (SELECT MIN(id) FROM workspace), 0, now(), 'system', now(), 'system', 0)");

        StreamObserver<UserDeletingResponse> streamObserver = mock(StreamObserver.class);

        userEventRemoteServiceGrpcServer.recordUserDeleting(
            UserDeletingRequest.newBuilder()
                .setUserId(77)
                .build(),
            streamObserver);

        verify(streamObserver).onCompleted();

        assertThat(jdbcTemplate.queryForList("SELECT id FROM api_key WHERE user_id = 77")).isEmpty();
        assertThat(jdbcTemplate.queryForList("SELECT id FROM workspace_user WHERE user_id = 77")).isEmpty();
    }

    @Test
    void testUserServiceCallsTheGatewayOverGrpc() {
        User user = new User();

        user.setId(1L);
        user.setLogin("admin@localhost.com");

        when(GATEWAY_USER_SERVICE.fetchUserByLogin("admin@localhost.com")).thenReturn(Optional.of(user));

        assertThat(userService).isInstanceOf(RemoteUserServiceClient.class);
        assertThat(userService.getUser("admin@localhost.com")
            .getId()).isEqualTo(1L);
    }

    @Nested
    @Import(RabbitMqContainerConfiguration.class)
    @TestPropertySource(properties = "bytechef.message-broker.provider=amqp")
    class AmqpMessageBrokerProvider {

        @Autowired
        private MessageBroker messageBroker;

        @Test
        void testAmqpMessageBrokerIsAvailable() {
            Class<?> messageBrokerClass = messageBroker.getClass();

            assertThat(messageBrokerClass.getName()).isEqualTo("com.bytechef.message.broker.amqp.AmqpMessageBroker");
        }
    }
}
