/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioJudgeRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class AiAgentScenarioJudgeOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalScenarioOwnershipResolver aiAgentEvalScenarioOwnershipResolver;
    private final AiAgentScenarioJudgeRepository aiAgentScenarioJudgeRepository;

    @SuppressFBWarnings("EI")
    public AiAgentScenarioJudgeOwnershipResolver(
        AiAgentScenarioJudgeRepository aiAgentScenarioJudgeRepository,
        AiAgentEvalScenarioOwnershipResolver aiAgentEvalScenarioOwnershipResolver,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalScenarioOwnershipResolver = aiAgentEvalScenarioOwnershipResolver;
        this.aiAgentScenarioJudgeRepository = aiAgentScenarioJudgeRepository;
    }

    @Override
    public String resourceType() {
        return "AiAgentScenarioJudge";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentScenarioJudge> aiAgentScenarioJudge = aiAgentScenarioJudgeRepository.findById(id);

        return aiAgentScenarioJudge.flatMap(
            scenarioJudge -> aiAgentEvalScenarioOwnershipResolver.fetchWorkflowId(
                scenarioJudge.getAgentEvalScenarioId()));
    }
}
