/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.platform.ai.usage.config.AiUsageIntTestConfiguration;
import com.bytechef.ee.platform.ai.usage.domain.AiUsage;
import com.bytechef.ee.platform.ai.usage.repository.AiUsageRepository;
import com.bytechef.platform.ai.model.catalog.CatalogModel;
import com.bytechef.platform.ai.model.catalog.Cost;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AiUsageIntTestConfiguration.class, properties = "bytechef.edition=ee")
class AiUsageServiceIntTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-12-16T10:00:00Z");
    private static final UUID WORKFLOW_UUID = UUID.fromString("6a6ea7a8-6f38-4cf5-8a2e-5d8f6f3f4c11");

    @Autowired
    private AiUsageRepository aiUsageRepository;

    @Autowired
    private AiUsageService aiUsageService;

    @Autowired
    private ModelCatalog modelCatalog;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private UserService userService;

    @AfterEach
    void afterEach() {
        aiUsageRepository.deleteAll();

        reset(modelCatalog, projectService, projectWorkflowService, userService);
    }

    @Test
    void testSaveModelCall() {
        CatalogModel catalogModel = mock(CatalogModel.class);

        when(catalogModel.cost()).thenReturn(
            new Cost(BigDecimal.TWO, BigDecimal.TEN, null, null, null, null, null, List.of()));
        when(modelCatalog.fetchModel("openai", "gpt-5.1")).thenReturn(Optional.of(catalogModel));

        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.AI_HUB)
            .agentId("ai_hub")
            .conversationId("thread-1")
            .environmentId(2L)
            .userId(7L)
            .workspaceId(3L)
            .build();

        AiUsage aiUsage = save(aiUsageContext);

        assertThat(aiUsage.getId()).isNotNull();
        assertThat(aiUsage.getSource()).isEqualTo(AiUsageSource.AI_HUB);
        assertThat(aiUsage.getAgentId()).isEqualTo("ai_hub");
        assertThat(aiUsage.getConversationId()).isEqualTo("thread-1");
        assertThat(aiUsage.getEnvironment()).isEqualTo(2);
        assertThat(aiUsage.getUserId()).isEqualTo(7L);
        assertThat(aiUsage.getWorkspaceId()).isEqualTo(3L);
        assertThat(aiUsage.getProvider()).isEqualTo("openAi");
        assertThat(aiUsage.getModel()).isEqualTo("gpt-5.1");
        assertThat(aiUsage.getInputTokens()).isEqualTo(1_000L);
        assertThat(aiUsage.getOutputTokens()).isEqualTo(100L);
        assertThat(aiUsage.getEstimatedCostUsd()).isEqualByComparingTo("0.003");
        assertThat(aiUsage.getDurationMs()).isEqualTo(150L);
        assertThat(aiUsage.getCreatedDate()).isEqualTo(CREATED_DATE);
    }

    @Test
    void testSaveLeavesTheCostOfAnUnpricedModelEmpty() {
        AiUsage aiUsage = save(
            AiUsageContext.builder(AiUsageSource.OTHER)
                .build());

        assertThat(aiUsage.getEstimatedCostUsd()).isNull();
        assertThat(aiUsage.getInputTokens()).isEqualTo(1_000L);
    }

    @Test
    void testSaveAttributesAWorkflowToItsProjectAndWorkspace() {
        mockProjectWorkflow(ProjectWorkflowType.WORKFLOW);

        AiUsage aiUsage = save(createWorkflowContext(PlatformType.AUTOMATION));

        assertThat(aiUsage.getSource()).isEqualTo(AiUsageSource.WORKFLOW);
        assertThat(aiUsage.getPlatformType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(aiUsage.getProjectId()).isEqualTo(11L);
        assertThat(aiUsage.getWorkspaceId()).isEqualTo(3L);
        assertThat(aiUsage.getWorkflowUuid()).isEqualTo(WORKFLOW_UUID.toString());
        assertThat(aiUsage.getJobId()).isEqualTo(5L);
        assertThat(aiUsage.getTaskExecutionId()).isEqualTo(6L);
    }

    @Test
    void testSaveLabelsAStandaloneAgent() {
        mockProjectWorkflow(ProjectWorkflowType.AI_AGENT);

        AiUsage aiUsage = save(createWorkflowContext(PlatformType.AUTOMATION));

        assertThat(aiUsage.getSource()).isEqualTo(AiUsageSource.AGENT);
        assertThat(aiUsage.getWorkflowUuid()).isEqualTo(WORKFLOW_UUID.toString());
        assertThat(aiUsage.getWorkspaceId()).isEqualTo(3L);
    }

    @Test
    void testSaveDoesNotAttributeAnEmbeddedWorkflowToAWorkspace() {
        mockProjectWorkflow(ProjectWorkflowType.WORKFLOW);

        AiUsage aiUsage = save(createWorkflowContext(PlatformType.EMBEDDED));

        assertThat(aiUsage.getProjectId()).isNull();
        assertThat(aiUsage.getWorkspaceId()).isNull();
    }

    @Test
    void testSaveResolvesTheUserByLogin() {
        User user = new User();

        user.setId(9L);

        when(userService.fetchUserByLogin("jane")).thenReturn(Optional.of(user));

        AiUsage aiUsage = save(
            AiUsageContext.builder(AiUsageSource.COPILOT)
                .userLogin("jane")
                .build());

        assertThat(aiUsage.getUserId()).isEqualTo(9L);
    }

    @Test
    void testSaveKeepsTheRowWhenTheAttributionFails() {
        when(projectWorkflowService.fetchWorkflowProjectWorkflow("workflow-1"))
            .thenThrow(new IllegalStateException("unavailable"));

        AiUsage aiUsage = save(createWorkflowContext(PlatformType.AUTOMATION));

        assertThat(aiUsage.getWorkflowId()).isEqualTo("workflow-1");
        assertThat(aiUsage.getWorkspaceId()).isNull();
    }

    @Test
    void testSaveKeepsTheRowWhenTheCostEstimationFails() {
        when(modelCatalog.fetchModel("openai", "gpt-5.1")).thenThrow(new IllegalStateException("unavailable"));

        AiUsage aiUsage = save(
            AiUsageContext.builder(AiUsageSource.COPILOT)
                .build());

        assertThat(aiUsage.getEstimatedCostUsd()).isNull();
        assertThat(aiUsage.getInputTokens()).isEqualTo(1_000L);
        assertThat(aiUsage.getOutputTokens()).isEqualTo(100L);
    }

    @Test
    void testSaveAttributesTheWorkflowWhenTheUserLookupFails() {
        mockProjectWorkflow(ProjectWorkflowType.WORKFLOW);

        when(userService.fetchUserByLogin("jane")).thenThrow(new UnsupportedOperationException());

        AiUsage aiUsage = save(
            AiUsageContext.builder(AiUsageSource.COPILOT)
                .userLogin("jane")
                .workflowId("workflow-1")
                .build());

        assertThat(aiUsage.getUserId()).isNull();
        assertThat(aiUsage.getProjectId()).isEqualTo(11L);
        assertThat(aiUsage.getWorkspaceId()).isEqualTo(3L);
    }

    @Test
    void testSaveKeepsAModelCallWithoutTokens() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .componentName("openAi")
            .build();

        aiUsageService.save(
            new AiUsageEvent(
                aiUsageContext, "openAi", "gpt-image-1", null, null, null, null, null, 150, CREATED_DATE));

        List<AiUsage> aiUsages = aiUsageRepository.findAll();

        assertThat(aiUsages).hasSize(1);

        AiUsage aiUsage = aiUsages.getFirst();

        assertThat(aiUsage.getModel()).isEqualTo("gpt-image-1");
        assertThat(aiUsage.getInputTokens()).isNull();
        assertThat(aiUsage.getOutputTokens()).isNull();
        assertThat(aiUsage.getEstimatedCostUsd()).isNull();
    }

    @Test
    void testRecorderSavesAPublishedEvent() {
        AiUsageEventPublisher.publish(createEvent(
            AiUsageContext.builder(AiUsageSource.COPILOT)
                .build()));

        await().untilAsserted(() -> assertThat(aiUsageRepository.count()).isEqualTo(1));
    }

    private void mockProjectWorkflow(ProjectWorkflowType projectWorkflowType) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(11L);
        when(project.getWorkspaceId()).thenReturn(3L);
        when(projectService.fetchProject(11L)).thenReturn(Optional.of(project));
        when(projectWorkflowService.fetchWorkflowProjectWorkflow("workflow-1"))
            .thenReturn(
                Optional.of(new ProjectWorkflow(11L, 1, "workflow-1", WORKFLOW_UUID, projectWorkflowType)));
    }

    private AiUsage save(AiUsageContext aiUsageContext) {
        aiUsageService.save(createEvent(aiUsageContext));

        List<AiUsage> aiUsages = aiUsageRepository.findAll();

        assertThat(aiUsages).hasSize(1);

        return aiUsages.getFirst();
    }

    private static AiUsageEvent createEvent(AiUsageContext aiUsageContext) {
        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150,
            CREATED_DATE);
    }

    private static AiUsageContext createWorkflowContext(PlatformType platformType) {
        return AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .jobId(5L)
            .jobPrincipalId(4L)
            .platformType(platformType)
            .taskExecutionId(6L)
            .workflowId("workflow-1")
            .build();
    }
}
