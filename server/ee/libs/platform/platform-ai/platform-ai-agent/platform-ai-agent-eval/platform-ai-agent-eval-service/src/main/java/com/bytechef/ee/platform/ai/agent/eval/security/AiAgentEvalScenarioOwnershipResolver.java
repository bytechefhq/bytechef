/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalScenarioRepository;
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
public class AiAgentEvalScenarioOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalScenarioRepository aiAgentEvalScenarioRepository;
    private final AiAgentEvalTestOwnershipResolver aiAgentEvalTestOwnershipResolver;

    @SuppressFBWarnings("EI")
    public AiAgentEvalScenarioOwnershipResolver(
        AiAgentEvalScenarioRepository aiAgentEvalScenarioRepository,
        AiAgentEvalTestOwnershipResolver aiAgentEvalTestOwnershipResolver,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalScenarioRepository = aiAgentEvalScenarioRepository;
        this.aiAgentEvalTestOwnershipResolver = aiAgentEvalTestOwnershipResolver;
    }

    @Override
    public String resourceType() {
        return "AiAgentEvalScenario";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentEvalScenario> aiAgentEvalScenario = aiAgentEvalScenarioRepository.findById(id);

        return aiAgentEvalScenario.flatMap(
            scenario -> aiAgentEvalTestOwnershipResolver.fetchWorkflowId(scenario.getAgentEvalTestId()));
    }
}
