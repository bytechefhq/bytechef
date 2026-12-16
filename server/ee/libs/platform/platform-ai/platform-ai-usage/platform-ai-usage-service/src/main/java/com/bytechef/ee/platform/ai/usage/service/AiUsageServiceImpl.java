/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.service;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.platform.ai.usage.contributor.AiUsageAttributionContributor;
import com.bytechef.ee.platform.ai.usage.cost.AiUsageCostEstimator;
import com.bytechef.ee.platform.ai.usage.domain.AiUsage;
import com.bytechef.ee.platform.ai.usage.repository.AiUsageRepository;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AiUsageServiceImpl implements AiUsageService {

    private static final int MAX_TEXT_LENGTH = 256;

    private static final Logger log = LoggerFactory.getLogger(AiUsageServiceImpl.class);

    private final List<AiUsageAttributionContributor> aiUsageAttributionContributors;
    private final AiUsageCostEstimator aiUsageCostEstimator;
    private final AiUsageRepository aiUsageRepository;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AiUsageServiceImpl(
        List<AiUsageAttributionContributor> aiUsageAttributionContributors, AiUsageCostEstimator aiUsageCostEstimator,
        AiUsageRepository aiUsageRepository, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, UserService userService) {

        this.aiUsageAttributionContributors = aiUsageAttributionContributors;
        this.aiUsageCostEstimator = aiUsageCostEstimator;
        this.aiUsageRepository = aiUsageRepository;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.userService = userService;
    }

    @Override
    public void save(AiUsageEvent aiUsageEvent) {
        AiUsageContext aiUsageContext = aiUsageEvent.context();

        AiUsage aiUsage = new AiUsage();

        aiUsage.setAgentId(truncate(aiUsageContext.agentId()));
        aiUsage.setCacheReadTokens(aiUsageEvent.cacheReadTokens());
        aiUsage.setCacheWriteTokens(aiUsageEvent.cacheWriteTokens());
        aiUsage.setComponentName(truncate(aiUsageContext.componentName()));
        aiUsage.setConversationId(truncate(aiUsageContext.conversationId()));
        aiUsage.setCreatedDate(aiUsageEvent.createdDate());
        aiUsage.setDurationMs(aiUsageEvent.durationMs());
        aiUsage.setEnvironment(aiUsageContext.environmentId());
        aiUsage.setEstimatedCostUsd(estimateCost(aiUsageEvent));
        aiUsage.setInputTokens(aiUsageEvent.inputTokens());
        aiUsage.setJobId(aiUsageContext.jobId());
        aiUsage.setModel(truncate(StringUtils.firstNonBlank(aiUsageEvent.model(), aiUsageEvent.responseModel())));
        aiUsage.setOutputTokens(aiUsageEvent.outputTokens());
        aiUsage.setPlatformType(aiUsageContext.platformType());
        aiUsage.setProvider(truncate(aiUsageEvent.provider()));
        aiUsage.setSource(aiUsageContext.source());
        aiUsage.setTaskExecutionId(aiUsageContext.taskExecutionId());
        aiUsage.setUserId(aiUsageContext.userId());
        aiUsage.setWorkflowId(truncate(aiUsageContext.workflowId()));
        aiUsage.setWorkspaceId(aiUsageContext.workspaceId());

        try {
            attributeUser(aiUsage, aiUsageContext);
        } catch (RuntimeException exception) {
            log.warn("Could not attribute the AI usage to its user", exception);
        }

        try {
            attribute(aiUsage, aiUsageContext);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not attribute the AI usage of workflow {}, job {}", aiUsageContext.workflowId(),
                aiUsageContext.jobId(), exception);
        }

        aiUsage = aiUsageRepository.save(aiUsage);

        contributeAttributions(aiUsage.getId(), aiUsageContext);
    }

    private void attribute(AiUsage aiUsage, AiUsageContext aiUsageContext) {
        PlatformType platformType = aiUsageContext.platformType();

        if (platformType != null && platformType != PlatformType.AUTOMATION) {
            return;
        }

        ProjectWorkflow projectWorkflow = fetchProjectWorkflow(aiUsageContext.workflowId());

        if (projectWorkflow != null) {
            aiUsage.setProjectId(projectWorkflow.getProjectId());
            aiUsage.setWorkflowUuid(projectWorkflow.getUuidAsString());

            if (aiUsageContext.source() == AiUsageSource.WORKFLOW
                && projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT) {

                aiUsage.setSource(AiUsageSource.AGENT);
            }
        }

        if (aiUsage.getWorkspaceId() != null && aiUsage.getProjectId() != null) {
            return;
        }

        Project project = fetchProject(aiUsage.getProjectId(), platformType, aiUsageContext.jobPrincipalId());

        if (project != null) {
            aiUsage.setProjectId(project.getId());

            if (aiUsage.getWorkspaceId() == null) {
                aiUsage.setWorkspaceId(project.getWorkspaceId());
            }
        }
    }

    private void attributeUser(AiUsage aiUsage, AiUsageContext aiUsageContext) {
        if (aiUsage.getUserId() != null || aiUsageContext.userLogin() == null) {
            return;
        }

        Optional<User> userOptional = userService.fetchUserByLogin(aiUsageContext.userLogin());

        aiUsage.setUserId(userOptional.map(User::getId)
            .orElse(null));
    }

    private void contributeAttributions(long aiUsageId, AiUsageContext aiUsageContext) {
        for (AiUsageAttributionContributor aiUsageAttributionContributor : aiUsageAttributionContributors) {
            try {
                aiUsageAttributionContributor.attribute(aiUsageId, aiUsageContext);
            } catch (RuntimeException exception) {
                log.warn("Could not attribute the AI usage {}", aiUsageId, exception);
            }
        }
    }

    private @Nullable BigDecimal estimateCost(AiUsageEvent aiUsageEvent) {
        try {
            return aiUsageCostEstimator.estimate(aiUsageEvent);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not estimate the AI usage cost of provider {}, model {}", aiUsageEvent.provider(),
                aiUsageEvent.model(), exception);

            return null;
        }
    }

    private @Nullable Project fetchProject(
        @Nullable Long projectId, @Nullable PlatformType platformType, @Nullable Long jobPrincipalId) {

        if (projectId != null) {
            return projectService.fetchProject(projectId)
                .orElse(null);
        }

        if (platformType == null || jobPrincipalId == null) {
            return null;
        }

        return projectService.getProjectDeploymentProject(jobPrincipalId);
    }

    private @Nullable ProjectWorkflow fetchProjectWorkflow(@Nullable String workflowId) {
        if (workflowId == null) {
            return null;
        }

        return projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)
            .orElse(null);
    }

    private static @Nullable String truncate(@Nullable String text) {
        return StringUtils.truncate(text, MAX_TEXT_LENGTH);
    }
}
