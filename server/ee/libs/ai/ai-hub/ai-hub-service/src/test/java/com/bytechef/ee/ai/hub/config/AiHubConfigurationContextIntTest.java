/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.server.LocalAgent;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.copilot.tool.catalog.AgentToolCatalogImpl;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.WorkspaceScopedToolCallbackFactory;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ReadProjectTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.advisor.AiHubTurnEndingToolResultAdvisor;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatClientResolver;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacadeImpl;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.PinnedToolSearchToolCallingAdvisor;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchAdvisorConfiguration;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.ee.ai.hub.usage.AiHubToolUsageMeter;
import com.bytechef.ee.ai.hub.web.graphql.AiHubChatArtifactGraphQlController;
import com.bytechef.ee.ai.hub.web.graphql.AiHubChatGraphQlController;
import com.bytechef.ee.ai.hub.web.graphql.AiHubToolApprovalGraphQlController;
import com.bytechef.ee.ai.hub.web.graphql.AiHubToolApprovalRuleGraphQlController;
import com.bytechef.ee.automation.assetfile.tool.config.ImageGeneratorAgentToolContributorConfiguration;
import com.bytechef.ee.automation.assetfile.tool.config.SlideBuilderAgentToolContributorConfiguration;
import com.bytechef.ee.automation.data.table.tool.config.DataAnalystAgentToolContributorConfiguration;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.ToolAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubConfigurationContextIntTest {

    private static final String THREAD_ID = "thread-context";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRuleRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testRegistersAgentsSessionMemoryAndPinnedToolsWhenHubAndCopilotAreEnabled() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasBean("aiHubSessionMemory");
                assertThat(context).hasSingleBean(AiHubSessionMemory.class);
                assertThat(context.getBeansOfType(LocalAgent.class)).containsOnlyKeys(
                    "aiHubAskSpringAIAgent", "aiHubBuildSpringAIAgent", "webhookBridgeAgent");
                assertTheChatFacadeHoldsTheBridge(context);

                AiHubSpringAIAgent askAgent = context.getBean("aiHubAskSpringAIAgent", AiHubSpringAIAgent.class);
                AiHubSpringAIAgent buildAgent = context.getBean("aiHubBuildSpringAIAgent", AiHubSpringAIAgent.class);

                assertThat(askAgent.getAgentId()).isEqualTo("ai_hub_ask");
                assertThat(buildAgent.getAgentId()).isEqualTo("ai_hub_build");

                assertThat(askAgent.getMode()).isEqualTo(Mode.ASK);
                assertThat(buildAgent.getMode()).isEqualTo(Mode.BUILD);
            });
    }

    @Test
    public void testStartsTheFullHubBeanGraphWhenHubAndCopilotAreEnabled() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(InFlightAiHubRunRegistry.class);
                assertThat(context).hasSingleBean(AiHubChatStreamer.class);
                assertThat(context).hasSingleBean(AiHubContinuationStarter.class);
                assertThat(context).hasSingleBean(AiHubChatServiceImpl.class);
                assertThat(context).hasSingleBean(AiHubToolApprovalFacade.class);
                assertThat(context).hasSingleBean(AiHubToolApprovalRuleFacade.class);
                assertThat(context).hasSingleBean(AiHubChatGraphQlController.class);
                assertThat(context).hasSingleBean(AiHubChatArtifactGraphQlController.class);
                assertThat(context).hasSingleBean(AiHubToolApprovalGraphQlController.class);
                assertThat(context).hasSingleBean(AiHubToolApprovalRuleGraphQlController.class);
                assertTheChatFacadeHoldsTheBridge(context);
            });
    }

    @Test
    public void testHubBeanGraphPersistsThroughTheJdbcRepositories() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                AiHubChatServiceImpl aiHubChatService = context.getBean(AiHubChatServiceImpl.class);

                AiHubChat createdChat = aiHubChatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID);

                assertThat(aiHubChatRepository.findByThreadId(THREAD_ID)).map(AiHubChat::getId)
                    .contains(createdChat.getId());

                AiHubToolApprovalRuleServiceImpl aiHubToolApprovalRuleService = context.getBean(
                    AiHubToolApprovalRuleServiceImpl.class);
                AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

                aiHubToolApprovalRule.setWorkspaceId(WORKSPACE_ID);
                aiHubToolApprovalRule.setToolName("deleteProject");
                aiHubToolApprovalRule.setMode(AiHubToolApprovalRule.Mode.EXEMPT);

                aiHubToolApprovalRuleService.save(aiHubToolApprovalRule);

                AiHubToolApprovalPolicy aiHubToolApprovalPolicy = context.getBean(AiHubToolApprovalPolicy.class);

                AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

                assertThat(decision.isGated("deleteProject")).isFalse();
            });
    }

    @Test
    public void testStartsNoHubBeansAndNoControllersWhenCopilotIsDisabled() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean("aiHubSessionMemory");
                assertThat(context).doesNotHaveBean(LocalAgent.class);
                assertThat(context).doesNotHaveBean(InFlightAiHubRunRegistry.class);
                assertThat(context).doesNotHaveBean(AiHubChatServiceImpl.class);
                assertThat(context).doesNotHaveBean(AiHubChatGraphQlController.class);
                assertThat(context).doesNotHaveBean(AiHubToolApprovalGraphQlController.class);
            });
    }

    @Test
    public void testStartupFailsWithoutSubAgentTools() {
        hubContextRunner(new AiHubAgentFixtures(Set.of()))
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> assertThat(context).getFailure()
                .rootCause()
                .hasMessageContaining("bytechef.ai.hub.enabled"));
    }

    @Test
    public void testBothAgentsRegisterTheTurnEndingToolResultAdvisor() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                for (String agentBeanName : List.of("aiHubAskSpringAIAgent", "aiHubBuildSpringAIAgent")) {
                    AiHubSpringAIAgent aiHubSpringAIAgent = context.getBean(agentBeanName, AiHubSpringAIAgent.class);

                    List<?> advisors = (List<?>) ReflectionTestUtils.getField(aiHubSpringAIAgent, "advisors");

                    assertThat(advisors).as(agentBeanName)
                        .hasAtLeastOneElementOfType(AiHubTurnEndingToolResultAdvisor.class);
                }
            });
    }

    @Test
    public void testStartsWithoutToolSearchWhenThereIsNoVectorStoreOrEmbeddingModel() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withUserConfiguration(AiHubPgVectorConfiguration.class, ToolSearchAdvisorConfiguration.class)
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeansOfType(AiHubGlobalToolCatalog.class)).containsOnlyKeys(
                    "aiHubAskGlobalToolCatalog", "aiHubBuildGlobalToolCatalog");
                assertThat(context.getBeanProvider(ToolSearchCatalogFeeder.class)
                    .getIfAvailable()).isNull();

                for (String agentBeanName : List.of("aiHubAskSpringAIAgent", "aiHubBuildSpringAIAgent")) {
                    assertThat(toolAdvisors(context, agentBeanName)).as(agentBeanName)
                        .isEmpty();
                }
            });
    }

    @Test
    public void testToolSearchStaysOffWithoutTheCopilotEmbeddingModel() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withUserConfiguration(AiHubPgVectorConfiguration.class, ToolSearchAdvisorConfiguration.class)
            .withBean(EmbeddingModel.class, () -> mock(EmbeddingModel.class))
            .withBean("pgVectorJdbcTemplate", JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withBean(BatchingStrategy.class, () -> mock(BatchingStrategy.class))
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeanProvider(ToolSearchCatalogFeeder.class)
                    .getIfAvailable()).isNull();

                for (String agentBeanName : List.of("aiHubAskSpringAIAgent", "aiHubBuildSpringAIAgent")) {
                    assertThat(toolAdvisors(context, agentBeanName)).as(agentBeanName)
                        .isEmpty();
                }
            });
    }

    @Test
    public void testBothAgentsRegisterOneToolSearchAdvisorWhenTheVectorStoreIsAvailable() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withUserConfiguration(ToolSearchAdvisorConfiguration.class)
            .withBean("toolSearchPgVectorStore", VectorStore.class, () -> mock(VectorStore.class))
            .withBean(PgVectorStoreProperties.class)
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                for (String agentBeanName : List.of("aiHubAskSpringAIAgent", "aiHubBuildSpringAIAgent")) {
                    assertThat(toolAdvisors(context, agentBeanName)).as(agentBeanName)
                        .singleElement()
                        .isInstanceOf(PinnedToolSearchToolCallingAdvisor.class);
                }

                assertThat(toolAdvisors(context, "aiHubAskSpringAIAgent"))
                    .doesNotContainAnyElementsOf(toolAdvisors(context, "aiHubBuildSpringAIAgent"));
            });
    }

    @Test
    public void testRegistersTheSubAgentsOnTheBuildAgentOnly() {
        hubContextRunner(new AiHubAgentFixtures(Set.of()))
            .withUserConfiguration(
                AgentToolCatalogConfiguration.class, DataAnalystAgentToolContributorConfiguration.class,
                ImageGeneratorAgentToolContributorConfiguration.class,
                SlideBuilderAgentToolContributorConfiguration.class)
            .withBean(AiHubToolUsageMeter.class)
            .withBean(AssetFileFacade.class, () -> mock(AssetFileFacade.class))
            .withBean(ApplicationProperties.class)
            .withBean(
                DataTableToolCallbacksFactory.class,
                () -> new DataTableToolCallbacksFactory(mock(WorkspaceDataTableFacade.class)))
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeansOfType(ToolCallback.class)).isEmpty();

                List<String> subAgentToolNames = List.of("data_analyst", "image_generator", "slide_builder");

                assertThat(toolNames(context.getBean("aiHubBuildSpringAIAgent", AiHubSpringAIAgent.class)))
                    .containsAll(subAgentToolNames);
                assertThat(toolNames(context.getBean("aiHubAskSpringAIAgent", AiHubSpringAIAgent.class)))
                    .doesNotContainAnyElementsOf(subAgentToolNames);
            });
    }

    @Test
    public void testSessionMemorySitsInsideTheToolCallingLoop() {
        hubContextRunner(AiHubAgentFixtures.withBuildWorkflow())
            .withPropertyValues("bytechef.ai.hub.enabled=true", "bytechef.ai.copilot.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                AiHubSessionMemory aiHubSessionMemory = context.getBean(AiHubSessionMemory.class);

                SessionMemoryAdvisor sessionMemoryAdvisor = aiHubSessionMemory.createSessionMemoryAdvisor();

                assertThat(sessionMemoryAdvisor).isInstanceOf(MemoryAdvisor.class);
                assertThat(sessionMemoryAdvisor.getOrder()).isGreaterThan(ToolCallingAdvisor.DEFAULT_ORDER);
            });
    }

    private static List<String> toolNames(AiHubSpringAIAgent agent) {
        return agent.getUnwrappedToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    private static List<Object> toolAdvisors(ApplicationContext context, String agentBeanName) {
        AiHubSpringAIAgent aiHubSpringAIAgent = context.getBean(agentBeanName, AiHubSpringAIAgent.class);

        List<?> advisors = (List<?>) ReflectionTestUtils.getField(aiHubSpringAIAgent, "advisors");

        return advisors == null ? List.of() : advisors.stream()
            .filter(ToolAdvisor.class::isInstance)
            .map(Object.class::cast)
            .toList();
    }

    private static void assertTheChatFacadeHoldsTheBridge(ApplicationContext context) {
        assertThat(context.getBeansOfType(WebhookBridgeAgent.class)).containsOnlyKeys("webhookBridgeAgent");

        WebhookBridgeAgent webhookBridgeAgent = context.getBean(WebhookBridgeAgent.class);
        AiHubChatFacadeImpl aiHubChatFacade = context.getBean(AiHubChatFacadeImpl.class);

        assertThat(ReflectionTestUtils.getField(aiHubChatFacade, "webhookBridgeAgent")).isSameAs(webhookBridgeAgent);
    }

    private ApplicationContextRunner hubContextRunner(AiHubAgentFixtures aiHubAgentFixtures) {
        return new ApplicationContextRunner()
            .withParent(applicationContext)
            .withPropertyValues("bytechef.ai.memory.provider=in_memory", "bytechef.edition=ee")
            .withUserConfiguration(
                AiHubConfiguration.class, InFlightAiHubRunRegistry.class, AiHubChatStreamer.class,
                AiHubContinuationStarter.class, AiHubChatServiceImpl.class, AiHubAgents.class,
                AiHubChatArtifactServiceImpl.class, AiHubToolApprovalServiceImpl.class,
                AiHubToolApprovalRuleServiceImpl.class, AiHubToolApprovalPolicy.class,
                AiHubToolApprovalFacadeImpl.class, AiHubToolApprovalRuleFacadeImpl.class, AiHubApprovalGate.class,
                AiHubChatFacadeImpl.class, AiHubChatArtifactFacadeImpl.class, AiHubChatTitleGenerator.class,
                AiHubChatGraphQlController.class, AiHubChatArtifactGraphQlController.class,
                AiHubToolApprovalGraphQlController.class, AiHubToolApprovalRuleGraphQlController.class,
                ResearchConfiguration.class, WebhookResumeRegistry.class, WorkflowChatGuard.class)
            .withBean(ChatModel.class, () -> aiHubAgentFixtures.chatModel)
            .withBean(ReadProjectTools.class, () -> aiHubAgentFixtures.readProjectTools)
            .withBean(ReadProjectWorkflowTools.class, () -> aiHubAgentFixtures.readProjectWorkflowTools)
            .withBean(WorkflowExecutionTools.class, () -> aiHubAgentFixtures.workflowExecutionTools)
            .withBean(ProjectTools.class, () -> aiHubAgentFixtures.projectTools)
            .withBean(ProjectWorkflowLifecycleTools.class, () -> aiHubAgentFixtures.projectWorkflowLifecycleTools)
            .withBean(
                DeploymentToolCallbacksFactory.class,
                () -> new DeploymentToolCallbacksFactory(
                    aiHubAgentFixtures.projectDeploymentFacade, mock(ProjectFacade.class),
                    mock(ProjectWorkflowService.class)))
            .withBean(InteractivePickerToolCallbacks.class, () -> aiHubAgentFixtures.interactivePickerToolCallbacks)
            .withBean(AgentToolCatalog.class, () -> aiHubAgentFixtures.agentToolCatalog)
            .withBean(ProjectWorkflowFacade.class, () -> aiHubAgentFixtures.projectWorkflowFacade)
            .withBean(DataTableService.class, () -> mock(DataTableService.class))
            .withBean(ProjectWorkflowService.class, () -> mock(ProjectWorkflowService.class))
            .withBean(PropertyService.class, () -> mock(PropertyService.class))
            .withBean(AiHubChatClientResolver.class, () -> mock(AiHubChatClientResolver.class))
            .withBean(WorkspaceScopedToolCallbackFactory.class,
                () -> aiHubAgentFixtures.workspaceScopedToolCallbackFactory)
            .withBean(ToolArtifactRecorder.class, () -> aiHubAgentFixtures.artifactRecorder)
            .withBean(SecurityContextRehydrator.class, () -> aiHubAgentFixtures.securityContextRehydrator)
            .withBean(JsonMapper.class, () -> JsonMapper.builder()
                .build())
            .withBean(WorkspaceAccessChecker.class, () -> mock(WorkspaceAccessChecker.class))
            .withBean(UserService.class, () -> mock(UserService.class))
            .withBean("workerExecutor", Executor.class, () -> Runnable::run)
            .withBean(CacheManager.class, ConcurrentMapCacheManager::new)
            .withBean(WebhookWorkflowExecutor.class, () -> mock(WebhookWorkflowExecutor.class))
            .withBean(ProjectDeploymentFacade.class, () -> aiHubAgentFixtures.projectDeploymentFacade)
            .withBean(WebSearchToolCallbackProvider.class, () -> mock(WebSearchToolCallbackProvider.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class AgentToolCatalogConfiguration {

        @Bean
        @Primary
        AgentToolCatalog realAgentToolCatalog(ObjectProvider<AgentToolContributor> agentToolContributorProvider) {
            return new AgentToolCatalogImpl(agentToolContributorProvider);
        }
    }
}
