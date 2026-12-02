/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Resolves the workflow and the environment an eval entity belongs to for the {@code @PreAuthorize} expressions of the
 * eval facade. An id that does not exist resolves to a workflow id no workflow has, so the permission check denies it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("aiAgentEvalWorkflowResolver")
public class AiAgentEvalWorkflowResolver {

    private static final String UNKNOWN_WORKFLOW_ID = "";

    private final AiAgentEvalResultRepository aiAgentEvalResultRepository;
    private final AiAgentEvalRunRepository aiAgentEvalRunRepository;
    private final Map<String, AbstractAiAgentEvalOwnershipResolver> ownershipResolvers;

    @SuppressFBWarnings("EI")
    AiAgentEvalWorkflowResolver(
        AiAgentEvalResultRepository aiAgentEvalResultRepository, AiAgentEvalRunRepository aiAgentEvalRunRepository,
        List<AbstractAiAgentEvalOwnershipResolver> ownershipResolvers) {

        this.aiAgentEvalResultRepository = aiAgentEvalResultRepository;
        this.aiAgentEvalRunRepository = aiAgentEvalRunRepository;
        this.ownershipResolvers = ownershipResolvers.stream()
            .collect(Collectors.toMap(AbstractAiAgentEvalOwnershipResolver::resourceType, Function.identity()));
    }

    public String getWorkflowId(String resourceType, long id) {
        AbstractAiAgentEvalOwnershipResolver ownershipResolver = ownershipResolvers.get(resourceType);

        if (ownershipResolver == null) {
            throw new IllegalArgumentException("Unsupported resource type: " + resourceType);
        }

        Optional<String> workflowId = ownershipResolver.fetchWorkflowId(id);

        return workflowId.orElse(UNKNOWN_WORKFLOW_ID);
    }

    public @Nullable Long getEnvironmentId(String resourceType, long id) {
        Optional<AiAgentEvalRun> aiAgentEvalRun = switch (resourceType) {
            case "AiAgentEvalResult" -> {
                Optional<AiAgentEvalResult> aiAgentEvalResult = aiAgentEvalResultRepository.findById(id);

                yield aiAgentEvalResult.flatMap(
                    result -> aiAgentEvalRunRepository.findById(result.getAgentEvalRunId()));
            }
            case "AiAgentEvalRun" -> aiAgentEvalRunRepository.findById(id);
            default -> throw new IllegalArgumentException("Unsupported resource type: " + resourceType);
        };

        return aiAgentEvalRun.map(AiAgentEvalRun::getEnvironmentId)
            .orElse(null);
    }
}
