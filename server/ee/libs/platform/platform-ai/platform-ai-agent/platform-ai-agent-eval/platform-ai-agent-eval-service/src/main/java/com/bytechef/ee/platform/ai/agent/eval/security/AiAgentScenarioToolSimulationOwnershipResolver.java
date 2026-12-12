/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioToolSimulationRepository;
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
public class AiAgentScenarioToolSimulationOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalScenarioOwnershipResolver aiAgentEvalScenarioOwnershipResolver;
    private final AiAgentScenarioToolSimulationRepository aiAgentScenarioToolSimulationRepository;

    @SuppressFBWarnings("EI")
    public AiAgentScenarioToolSimulationOwnershipResolver(
        AiAgentScenarioToolSimulationRepository aiAgentScenarioToolSimulationRepository,
        AiAgentEvalScenarioOwnershipResolver aiAgentEvalScenarioOwnershipResolver,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalScenarioOwnershipResolver = aiAgentEvalScenarioOwnershipResolver;
        this.aiAgentScenarioToolSimulationRepository = aiAgentScenarioToolSimulationRepository;
    }

    @Override
    public String resourceType() {
        return "AiAgentScenarioToolSimulation";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentScenarioToolSimulation> toolSimulation = aiAgentScenarioToolSimulationRepository.findById(id);

        return toolSimulation.flatMap(
            scenarioToolSimulation -> aiAgentEvalScenarioOwnershipResolver.fetchWorkflowId(
                scenarioToolSimulation.getAgentEvalScenarioId()));
    }
}
