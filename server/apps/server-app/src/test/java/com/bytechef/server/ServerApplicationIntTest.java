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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ai.copilot.config.CopilotConfiguration;
import com.bytechef.ai.copilot.config.CopilotPgVectorConfiguration;
import com.bytechef.ai.copilot.service.CopilotVectorStoreService;
import com.bytechef.ai.copilot.web.rest.CopilotApiController;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.automation.assetfile.service.AssetFileVersionService;
import com.bytechef.automation.assetfile.web.graphql.AssetFileGraphQlController;
import com.bytechef.automation.assetfile.web.rest.AssetFilePublicDownloadController;
import com.bytechef.automation.assetfile.web.rest.AssetFileRestController;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityExpressionHandler;
import com.bytechef.automation.configuration.web.rest.WorkflowApiController;
import com.bytechef.automation.data.table.web.rest.DataTableFileApiController;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.service.WorkspaceKnowledgeBaseService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.ai.hub.web.rest.AiHubApiController;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.automation.knowledgebase.promotion.contributor.KnowledgeBasePromotionContributor;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacadeImpl;
import com.bytechef.ee.embedded.workflow.execution.job.AppEventDispatchJob;
import com.bytechef.ee.tenant.multi.pgvector.MultiTenantPgVectorStore;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.definition.ClusterRootComponentDefinition;
import com.bytechef.platform.component.log.JdbcLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentChunkFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentLoader;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseTagFacade;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentTagService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.platform.oauth2.authorizationserver.config.Oauth2AuthorizationServerConfiguration;
import com.bytechef.platform.scheduler.SingleCoordinatorCheck;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.executor.WebhookWorkflowSyncExecutor;
import com.bytechef.platform.webhook.web.rest.ApprovalController;
import com.bytechef.platform.webhook.web.rest.CallbackController;
import com.bytechef.platform.webhook.web.rest.FileEntryController;
import com.bytechef.platform.webhook.web.rest.JobResumeController;
import com.bytechef.platform.webhook.web.rest.WebhookTriggerController;
import com.bytechef.platform.webhook.web.websocket.WebhookWebSocketConfiguration;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import jakarta.servlet.Filter;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(properties = "bytechef.ai.vectorstore.pgvector.dimensions=768")
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
class ServerApplicationIntTest {

    private static final Class<?>[] ASSET_FILE_TYPES = {
        AssetFileFacade.class, AssetFileGraphQlController.class, AssetFilePublicDownloadController.class,
        AssetFileRestController.class, AssetFileService.class,
        AssetFileSystemFacade.class, AssetFileTagService.class, AssetFileVersionService.class
    };

    private static final String[] ASSET_FILE_BEAN_NAMES = {
        "assetFileFileStorage", "assetFileSearchAssetProvider", "assetFile_v1_ComponentHandler"
    };

    private static final Class<?>[] WEBHOOK_ENDPOINT_TYPES = {
        WebhookTriggerController.class, CallbackController.class, ApprovalController.class,
        JobResumeController.class, FileEntryController.class, WebhookWebSocketConfiguration.class
    };

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ComponentDefinitionRegistry componentDefinitionRegistry;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Autowired
    private Scheduler scheduler;

    @Test
    void testContextLoads() {
    }

    @Test
    void testAnAccountWithApprovalTasksCanBeDeleted() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update(
            """
                INSERT INTO "user"
                    (id, login, password_hash, email, activated, uuid, created_by, created_date, last_modified_by,
                     last_modified_date)
                VALUES (990021, 'leaver', 'n/a', 'leaver@example.com', true, gen_random_uuid(), 'test', now(), 'test',
                        now())
                """);

        ApprovalTaskService approvalTaskService = applicationContext.getBean(ApprovalTaskService.class);
        UserService userService = applicationContext.getBean(UserService.class);

        List<Long> approvalTaskIds = Stream.of(ApprovalTask.Status.OPEN, ApprovalTask.Status.COMPLETED)
            .map(status -> createApprovalTask(approvalTaskService, status))
            .toList();

        userService.delete("leaver");

        assertThat(userService.fetchUserByLogin("leaver")).isEmpty();
        assertThat(approvalTaskIds).allSatisfy(approvalTaskId -> {
            ApprovalTask approvalTask = approvalTaskService.getApprovalTask(approvalTaskId);

            assertThat(approvalTask.getAssigneeId()).isNull();

            approvalTaskService.delete(approvalTaskId);
        });
    }

    @Test
    void testQuartzStartsUnclusteredWithDatabaseRowLocks() throws Exception {
        assertThat(scheduler.isStarted()).isTrue();
        assertThat(scheduler.getMetaData()
            .isJobStoreClustered()).isFalse();

        List<String> lockNames = new JdbcTemplate(dataSource).queryForList(
            "SELECT lock_name FROM qrtz_locks", String.class);

        assertThat(lockNames).contains("TRIGGER_ACCESS");
    }

    @Test
    void testAssetFileBeansPresentByDefault() {
        for (Class<?> type : ASSET_FILE_TYPES) {
            assertThat(applicationContext.getBeanNamesForType(type)).as(type.getSimpleName())
                .isNotEmpty();
        }

        for (String beanName : ASSET_FILE_BEAN_NAMES) {
            assertThat(applicationContext.containsBean(beanName)).as(beanName)
                .isTrue();
        }
    }

    @Test
    void testLoginAndEmbeddedPagesAreEnabledByDefault() {
        Map<String, SecurityFilterChain> securityFilterChains = applicationContext.getBeansOfType(
            SecurityFilterChain.class);

        assertThat(securityFilterChains.values())
            .flatExtracting(SecurityFilterChain::getFilters)
            .hasAtLeastOneElementOfType(UsernamePasswordAuthenticationFilter.class)
            .hasAtLeastOneElementOfType(RememberMeAuthenticationFilter.class);
        assertThat(applicationContext.containsBean("embeddedPageAuthorizeHttpRequestContributor")).isTrue();
    }

    @Test
    void testCopilotBeansNotPresentWhenFeatureDisabled() {
        // Verify that Copilot beans are not present when bytechef.ai.copilot.enabled is false
        assertThat(applicationContext.getBeanNamesForType(CopilotConfiguration.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(CopilotVectorStoreService.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(CopilotPgVectorConfiguration.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(CopilotApiController.class)).isEmpty();
    }

    @Test
    void testKnowledgeBaseBeansNotPresentWhenFeatureDisabled() {
        // Verify that knowledge base services are not present when the feature is disabled
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseService.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseDocumentService.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseDocumentChunkService.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseTagFacade.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseDocumentTagService.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(WorkspaceKnowledgeBaseService.class)).isEmpty();

        // Verify that knowledge base facades are not present
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseFacade.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseDocumentFacade.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBaseDocumentChunkFacade.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(WorkspaceKnowledgeBaseFacade.class)).isEmpty();
        assertThat(applicationContext.getBeanNamesForType(KnowledgeBasePromotionContributor.class)).isEmpty();
    }

    @Test
    void testAutomationMethodSecurityExpressionHandlerIsRegistered() {
        assertThat(applicationContext.getBean(MethodSecurityExpressionHandler.class))
            .isInstanceOf(AutomationMethodSecurityExpressionHandler.class);
    }

    @Test
    void testPgVectorDimensionsFollowBytechefProperty() {
        assertThat(environment.getProperty("spring.ai.vectorstore.pgvector.dimensions", Integer.class))
            .isEqualTo(768);
    }

    @Test
    void testClusterElementTypeNamesOfEveryComponentAreDeclared() {
        SoftAssertions softAssertions = new SoftAssertions();
        Set<String> clusterRootNames = new TreeSet<>();

        for (ComponentDefinition componentDefinition : componentDefinitionRegistry.getStaticComponentDefinitions()) {
            if (!(componentDefinition instanceof ClusterRootComponentDefinition clusterRootComponentDefinition)) {
                continue;
            }

            String componentName = componentDefinition.getName();

            clusterRootNames.add(componentName);

            Set<String> declaredNames = new HashSet<>();

            for (ClusterElementType clusterElementType : clusterRootComponentDefinition.getClusterElementTypes()) {
                declaredNames.add(clusterElementType.name());
                declaredNames.add(clusterElementType.key());
            }

            assertTypeNamesDeclared(
                softAssertions, componentName, "action", getActionNames(componentDefinition),
                clusterRootComponentDefinition.getActionClusterElementTypes(), declaredNames);
            assertTypeNamesDeclared(
                softAssertions, componentName, "cluster element", getClusterElementNames(componentDefinition),
                clusterRootComponentDefinition.getClusterElementClusterElementTypes(), declaredNames);
        }

        softAssertions.assertAll();

        assertThat(clusterRootNames).contains("aiAgent", "aiAgentUtils", "dataStream", "pinecone");
    }

    @Test
    void testNoClusterElementSharesItsNameWithAnUnrelatedAction() {
        Set<String> sharedNames = new TreeSet<>();

        for (ComponentDefinition componentDefinition : componentDefinitionRegistry.getStaticComponentDefinitions()) {
            Set<String> actionNames = getActionNames(componentDefinition);

            for (ClusterElementDefinition<?> clusterElementDefinition : componentDefinition.getClusterElements()) {
                ClusterElementType clusterElementType = clusterElementDefinition.getType();

                if (!"tools".equals(clusterElementType.key()) &&
                    actionNames.contains(clusterElementDefinition.getName())) {

                    sharedNames.add(
                        "%s/%s/%s".formatted(
                            componentDefinition.getName(), clusterElementType.key(),
                            clusterElementDefinition.getName()));
                }
            }
        }

        assertThat(sharedNames).containsExactly("script/processor/python");
    }

    @Test
    void testSpringBatchTablesAreCreated() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData databaseMetaData = connection.getMetaData();

            assertThat(tableExists(databaseMetaData, "batch_job_instance")).isTrue();
            assertThat(tableExists(databaseMetaData, "batch_job_execution")).isTrue();
            assertThat(tableExists(databaseMetaData, "batch_step_execution")).isTrue();
        }
    }

    @Test
    void testFileOfADataTableRowNeedsASignedInPerson() throws Exception {
        MockMvc mockMvc = createMockMvc(applicationContext);

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(
            "GET", "/api/automation/internal/data-tables/1/rows/1/files/photo/content");

        ServletRequestPathUtils.parseAndCache(mockHttpServletRequest);

        HandlerExecutionChain handlerExecutionChain = applicationContext.getBean(
            "requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
            .getHandler(mockHttpServletRequest);

        assertThat(handlerExecutionChain).isNotNull();
        assertThat(((HandlerMethod) handlerExecutionChain.getHandler()).getBeanType())
            .isEqualTo(DataTableFileApiController.class);

        mockMvc.perform(get("/api/automation/internal/data-tables/1/rows/1/files/photo/content?environmentId=0"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().string(""));
    }

    private static MockMvc createMockMvc(ApplicationContext applicationContext) {
        return MockMvcBuilders.webAppContextSetup((WebApplicationContext) applicationContext)
            .addFilters(applicationContext.getBean("springSecurityFilterChain", Filter.class))
            .build();
    }

    private static long createApprovalTask(ApprovalTaskService approvalTaskService, ApprovalTask.Status status) {
        ApprovalTask approvalTask = ApprovalTask.ofRequest("Approve the order", null, "leaver", null);

        approvalTask.setAssigneeId(990021L);
        approvalTask.setStatus(status);

        approvalTask = approvalTaskService.create(approvalTask);

        return Objects.requireNonNull(approvalTask.getId());
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "bytechef.oauth2.authorization-server.enabled=true", "bytechef.edition=ee"
        })
    @Import({
        PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
    })
    class AuthorizationServerEnabled {

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        void testAppEventTriggerFacadeIsPresentInTheEnterpriseEdition() {
            assertThat(applicationContext.getBeanNamesForType(AppEventTriggerFacade.class)).hasSize(1);
        }

        @Test
        void testAppEventDispatchBeansArePresentOnceInTheEnterpriseEdition() {
            assertThat(applicationContext.getBeanNamesForType(AppEventDispatchFacadeImpl.class)).hasSize(1);
            assertThat(applicationContext.getBeanNamesForType(AppEventDispatchJob.class)).hasSize(1);
        }

        @Test
        void testContextLoadsWithAuthorizationServerEnabled() {
            assertThat(applicationContext.getBeanNamesForType(Oauth2AuthorizationServerConfiguration.class))
                .isNotEmpty();
        }

        @Test
        void testFileColumnNamedLikeTheMcpEndpointReachesTheFileOfTheDataTableRow() throws Exception {
            SecurityContext securityContext = new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(
                    "admin", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

            MockHttpSession mockHttpSession = new MockHttpSession();

            mockHttpSession.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

            createMockMvc(applicationContext)
                .perform(
                    get("/api/automation/internal/data-tables/1/rows/1/files/mcp/content?environmentId=0")
                        .session(mockHttpSession))
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("The file does not exist"));
        }
    }

    private static void assertTypeNamesDeclared(
        SoftAssertions softAssertions, String componentName, String ownerKind, Set<String> ownerNames,
        Map<String, List<String>> ownerTypeNames, Set<String> declaredNames) {

        for (Map.Entry<String, List<String>> entry : ownerTypeNames.entrySet()) {
            if (!ownerNames.contains(entry.getKey())) {
                continue;
            }

            softAssertions.assertThat(declaredNames)
                .as("element types of %s, used by its %s %s", componentName, ownerKind, entry.getKey())
                .containsAll(entry.getValue());
        }
    }

    private static Set<String> getActionNames(ComponentDefinition componentDefinition) {
        Set<String> actionNames = new HashSet<>();

        for (ActionDefinition actionDefinition : componentDefinition.getActions()) {
            actionNames.add(actionDefinition.getName());
        }

        return actionNames;
    }

    private static Set<String> getClusterElementNames(ComponentDefinition componentDefinition) {
        Set<String> clusterElementNames = new HashSet<>();

        for (ClusterElementDefinition<?> clusterElementDefinition : componentDefinition.getClusterElements()) {
            clusterElementNames.add(clusterElementDefinition.getName());
        }

        return clusterElementNames;
    }

    private static boolean tableExists(DatabaseMetaData databaseMetaData, String tableName) throws Exception {
        try (ResultSet resultSet = databaseMetaData.getTables(null, null, tableName, null)) {
            if (resultSet.next()) {
                return true;
            }
        }

        try (ResultSet resultSet = databaseMetaData.getTables(
            null, null, tableName.toUpperCase(Locale.ROOT), null)) {

            return resultSet.next();
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.asset-file.enabled=false", "spring.quartz.scheduler-name=assetFileDisabledScheduler"
    })
    class AssetFileDisabled {

        @Autowired
        private ApplicationContext assetFileDisabledApplicationContext;

        @Test
        void testAssetFileBeansNotPresentWhenFeatureDisabled() {
            for (Class<?> type : ASSET_FILE_TYPES) {
                assertThat(assetFileDisabledApplicationContext.getBeanNamesForType(type)).as(type.getSimpleName())
                    .isEmpty();
            }

            for (String beanName : ASSET_FILE_BEAN_NAMES) {
                assertThat(assetFileDisabledApplicationContext.containsBean(beanName)).as(beanName)
                    .isFalse();
            }
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.edition=ce", "spring.quartz.scheduler-name=communityEditionScheduler"
    })
    class CommunityEdition {

        @Autowired
        private ApplicationContext communityEditionApplicationContext;

        @Test
        void testContextLoadsInCommunityEdition() {
            assertThat(communityEditionApplicationContext.getBeanNamesForType(WorkspaceScopeCache.class))
                .isEmpty();
            assertThat(communityEditionApplicationContext.getBeanNamesForType(SingleCoordinatorCheck.class))
                .isNotEmpty();
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.mcp.server.enabled=true",
        "spring.quartz.scheduler-name=defaultAiSurfacesScheduler"
    })
    class DefaultAiSurfaces {

        @Autowired
        private ApplicationContext defaultAiSurfacesApplicationContext;

        @Test
        void testContextLoadsWithTheCopilotAndTheAiHubAndNoAiProvider() {
            assertThat(defaultAiSurfacesApplicationContext.getBeanNamesForType(CopilotApiController.class))
                .isNotEmpty();
            assertThat(defaultAiSurfacesApplicationContext.getBeanNamesForType(AiHubApiController.class))
                .isNotEmpty();
        }

        @Test
        void testTheAiHubAndTheManagementMcpServerHaveTheToolsOfEveryCopilot() {
            CopilotToolCoverage copilotToolCoverage = CopilotToolCoverage.of(defaultAiSurfacesApplicationContext);

            assertThat(copilotToolCoverage.copilotToolNames()).isNotEmpty();

            SoftAssertions.assertSoftly(softly -> {
                softly.assertThat(copilotToolCoverage.copilotsWithoutTools())
                    .as("Copilots without tools")
                    .containsExactlyInAnyOrderElementsOf(CopilotToolCoverage.COPILOTS_WITHOUT_TOOLS);
                assertToolsCovered(
                    softly, "AI Hub in Ask mode", copilotToolCoverage.missingFromAiHubAsk(),
                    copilotToolCoverage.aiHubAskToolNames(), CopilotToolCoverage.ONLY_IN_COPILOTS_ASK,
                    CopilotToolCoverage.AI_HUB_ASK_REPLACEMENTS);
                assertToolsCovered(
                    softly, "AI Hub in Build mode", copilotToolCoverage.missingFromAiHubBuild(),
                    copilotToolCoverage.aiHubBuildToolNames(), CopilotToolCoverage.ONLY_IN_COPILOTS_BUILD,
                    CopilotToolCoverage.AI_HUB_BUILD_REPLACEMENTS);
                assertToolsCovered(
                    softly, "management MCP server", copilotToolCoverage.missingFromManagementMcp(),
                    copilotToolCoverage.managementMcpToolNames(), CopilotToolCoverage.ONLY_IN_BYTECHEF_UI,
                    CopilotToolCoverage.MANAGEMENT_MCP_REPLACEMENTS);
            });
        }

        private static void assertToolsCovered(
            SoftAssertions softly, String surface, Map<String, Set<String>> copilotNamesByMissingToolName,
            Set<String> surfaceToolNames, Set<String> intentionallyMissingToolNames, Map<String, String> replacements) {

            Set<String> expectedToolNames = new TreeSet<>(intentionallyMissingToolNames);

            expectedToolNames.addAll(replacements.keySet());

            softly.assertThat(copilotNamesByMissingToolName.keySet())
                .as("Tools missing from the %s, by Copilot: %s", surface, copilotNamesByMissingToolName)
                .containsExactlyInAnyOrderElementsOf(expectedToolNames);
            softly.assertThat(surfaceToolNames)
                .as("Tools of the %s that replace missing ones", surface)
                .containsAll(replacements.values());
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        properties = {
            "bytechef.ai.copilot.enabled=true", "bytechef.ai.knowledge-base.enabled=true",
            "bytechef.ai.mcp.server.enabled=true", "bytechef.ai.vectorstore.provider=pgvector",
            "bytechef.edition=ee", "bytechef.tenant.mode=multi", "spring.quartz.scheduler-name=multiTenantScheduler"
        })
    @Import(ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class)
    @Testcontainers
    class MultiTenantKnowledgeBase {

        @Container
        private static final PostgreSQLContainer<?> POSTGRE_SQL_CONTAINER = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16")
                .asCompatibleSubstituteFor("postgres"));

        @Autowired
        private ApplicationContext multiTenantApplicationContext;

        @DynamicPropertySource
        static void registerProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
            for (String prefix : List.of("bytechef.ai.vectorstore.pgvector", "bytechef.datasource")) {
                dynamicPropertyRegistry.add(prefix + ".password", POSTGRE_SQL_CONTAINER::getPassword);
                dynamicPropertyRegistry.add(prefix + ".url", POSTGRE_SQL_CONTAINER::getJdbcUrl);
                dynamicPropertyRegistry.add(prefix + ".username", POSTGRE_SQL_CONTAINER::getUsername);
            }
        }

        @Test
        void testContextLoadsWithTheKnowledgeBase() {
            assertThat(multiTenantApplicationContext.getBeanNamesForType(KnowledgeBaseDocumentLoader.class))
                .hasSize(1);
            assertThat(multiTenantApplicationContext.getBean("knowledgeBasePgVectorStore"))
                .isInstanceOf(MultiTenantPgVectorStore.class);
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.file-storage.provider=jdbc", "spring.quartz.scheduler-name=jdbcFileStorageScheduler"
    })
    class JdbcFileStorageIntTest {

        @Autowired
        private ApplicationContext jdbcFileStorageApplicationContext;

        @Test
        void testStoresComponentLogsInTheDatabase() {
            assertThat(jdbcFileStorageApplicationContext.getBean(LogFileStorage.class))
                .isInstanceOf(JdbcLogFileStorage.class);
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.coordinator.enabled=false", "bytechef.worker.enabled=false",
            "spring.quartz.scheduler-name=webhookNodeScheduler"
        })
    class WebhookNode {

        @Autowired
        private ApplicationContext applicationContext;

        @Autowired
        private Scheduler scheduler;

        @Test
        void testSchedulerStaysInStandby() throws Exception {
            assertThat(scheduler.isStarted()).isFalse();
            assertThat(scheduler.isInStandbyMode()).isTrue();
        }

        @Test
        void testWebhookEndpointsArePresent() {
            for (Class<?> type : WEBHOOK_ENDPOINT_TYPES) {
                assertThat(applicationContext.getBeanNamesForType(type)).as(type.getSimpleName())
                    .isNotEmpty();
            }
        }

        @Test
        void testWebhookExecutionBeansArePresent() {
            for (Class<?> type : new Class<?>[] {
                WebhookWorkflowExecutor.class, WebhookWorkflowSyncExecutor.class, PrincipalJobFacade.class,
                TaskFileStorage.class, SseStreamBridgeRegistry.class, TaskHandlerRegistry.class
            }) {
                assertThat(applicationContext.getBeanNamesForType(type)).as(type.getSimpleName())
                    .isNotEmpty();
            }

            assertThat(applicationContext.containsBean("sseStreamMessageBrokerConfigurer")).isTrue();
        }

        @Test
        void testCoordinatorControllersAreAbsent() {
            assertThat(applicationContext.getBeanNamesForType(WorkflowApiController.class)).isEmpty();
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.webhook.enabled=false", "spring.quartz.scheduler-name=noWebhookScheduler"
        })
    class CoordinatorWithoutWebhooks {

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        void testWebhookEndpointsAreAbsent() {
            for (Class<?> type : WEBHOOK_ENDPOINT_TYPES) {
                assertThat(applicationContext.getBeanNamesForType(type)).as(type.getSimpleName())
                    .isEmpty();
            }

            assertThat(applicationContext.containsBean("sseStreamMessageBrokerConfigurer")).isFalse();
        }

        @Test
        void testCoordinatorControllersArePresent() {
            assertThat(applicationContext.getBeanNamesForType(WorkflowApiController.class)).isNotEmpty();
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.scheduler.quartz.clustered=true", "bytechef.scheduler.quartz.cluster-checkin-interval=7000",
            "spring.quartz.scheduler-name=clusteredScheduler"
        })
    class ClusteredScheduler {

        @Autowired
        private Scheduler scheduler;

        @Test
        void testSchedulerIsClustered() throws Exception {
            assertThat(scheduler.getMetaData()
                .isJobStoreClustered()).isTrue();
        }
    }

    @TestConfiguration
    static class ServerApplicationIntTestConfiguration {

        @Bean
        @Primary
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }
    }
}
