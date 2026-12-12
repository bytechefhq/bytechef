/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalTestRepository;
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
public class AiAgentEvalTestOwnershipResolver extends AbstractAiAgentEvalOwnershipResolver {

    private final AiAgentEvalTestRepository aiAgentEvalTestRepository;

    @SuppressFBWarnings("EI")
    public AiAgentEvalTestOwnershipResolver(
        AiAgentEvalTestRepository aiAgentEvalTestRepository,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        super(permissionServiceProvider);

        this.aiAgentEvalTestRepository = aiAgentEvalTestRepository;
    }

    @Override
    public String resourceType() {
        return "AiAgentEvalTest";
    }

    @Override
    Optional<String> fetchWorkflowId(long id) {
        Optional<AiAgentEvalTest> aiAgentEvalTest = aiAgentEvalTestRepository.findById(id);

        return aiAgentEvalTest.map(AiAgentEvalTest::getWorkflowId);
    }
}
