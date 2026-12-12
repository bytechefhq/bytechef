/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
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
public class AiAgentEvalRunOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalRunRepository aiAgentEvalRunRepository;

    @SuppressFBWarnings("EI")
    public AiAgentEvalRunOwnershipResolver(
        AiAgentEvalRunRepository aiAgentEvalRunRepository,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalRunRepository = aiAgentEvalRunRepository;
    }

    @Override
    public String resourceType() {
        return "AiAgentEvalRun";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentEvalRun> aiAgentEvalRun = aiAgentEvalRunRepository.findById(id);

        return aiAgentEvalRun.map(AiAgentEvalRun::getWorkflowId);
    }
}
