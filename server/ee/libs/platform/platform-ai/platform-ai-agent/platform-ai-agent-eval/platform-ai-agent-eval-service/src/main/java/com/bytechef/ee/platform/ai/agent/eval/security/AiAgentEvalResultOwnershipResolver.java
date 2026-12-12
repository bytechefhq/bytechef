/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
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
public class AiAgentEvalResultOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalResultRepository aiAgentEvalResultRepository;
    private final AiAgentEvalRunOwnershipResolver aiAgentEvalRunOwnershipResolver;

    @SuppressFBWarnings("EI")
    public AiAgentEvalResultOwnershipResolver(
        AiAgentEvalResultRepository aiAgentEvalResultRepository,
        AiAgentEvalRunOwnershipResolver aiAgentEvalRunOwnershipResolver,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalResultRepository = aiAgentEvalResultRepository;
        this.aiAgentEvalRunOwnershipResolver = aiAgentEvalRunOwnershipResolver;
    }

    @Override
    public String resourceType() {
        return "AiAgentEvalResult";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentEvalResult> aiAgentEvalResult = aiAgentEvalResultRepository.findById(id);

        return aiAgentEvalResult.flatMap(
            result -> aiAgentEvalRunOwnershipResolver.fetchWorkflowId(result.getAgentEvalRunId()));
    }
}
