/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentJudgeRepository;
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
public class AiAgentJudgeOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentJudgeRepository aiAgentJudgeRepository;

    @SuppressFBWarnings("EI")
    public AiAgentJudgeOwnershipResolver(
        AiAgentJudgeRepository aiAgentJudgeRepository, ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentJudgeRepository = aiAgentJudgeRepository;
    }

    @Override
    public String resourceType() {
        return "AiAgentJudge";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentJudge> aiAgentJudge = aiAgentJudgeRepository.findById(id);

        return aiAgentJudge.map(AiAgentJudge::getWorkflowId);
    }
}
