/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.agent.eval.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
public class AiAgentEvalOwnershipResolverConfiguration {

    private final AiAgentEvalWorkflowService aiAgentEvalWorkflowService;
    private final ObjectProvider<PermissionService> permissionServiceProvider;

    @SuppressFBWarnings("EI")
    public AiAgentEvalOwnershipResolverConfiguration(
        AiAgentEvalWorkflowService aiAgentEvalWorkflowService,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        this.aiAgentEvalWorkflowService = aiAgentEvalWorkflowService;
        this.permissionServiceProvider = permissionServiceProvider;
    }

    @Bean
    ResourceOwnershipResolver aiAgentEvalResultOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentEvalResult", aiAgentEvalWorkflowService::fetchEvalResultWorkflowId, permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentEvalRunOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentEvalRun", aiAgentEvalWorkflowService::fetchEvalRunWorkflowId, permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentEvalScenarioOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentEvalScenario", aiAgentEvalWorkflowService::fetchEvalScenarioWorkflowId, permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentEvalTestOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentEvalTest", aiAgentEvalWorkflowService::fetchEvalTestWorkflowId, permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentJudgeOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentJudge", aiAgentEvalWorkflowService::fetchJudgeWorkflowId, permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentScenarioJudgeOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentScenarioJudge", aiAgentEvalWorkflowService::fetchScenarioJudgeWorkflowId,
            permissionServiceProvider);
    }

    @Bean
    ResourceOwnershipResolver aiAgentScenarioToolSimulationOwnershipResolver() {
        return new AiAgentEvalOwnershipResolver(
            "AiAgentScenarioToolSimulation", aiAgentEvalWorkflowService::fetchScenarioToolSimulationWorkflowId,
            permissionServiceProvider);
    }
}
