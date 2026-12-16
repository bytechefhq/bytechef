/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
class AgentEvalResultServiceImpl implements AiAgentEvalResultService {

    private final AiAgentEvalResultRepository agentEvalResultRepository;

    AgentEvalResultServiceImpl(AiAgentEvalResultRepository agentEvalResultRepository) {
        this.agentEvalResultRepository = agentEvalResultRepository;
    }

    @Override
    public AiAgentEvalResult createAgentEvalResult(AiAgentEvalResult aiAgentEvalResult) {
        return agentEvalResultRepository.save(aiAgentEvalResult);
    }

    @Override
    public void deleteAgentEvalResult(long id) {
        agentEvalResultRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalResult> fetchAgentEvalResult(long id) {
        return agentEvalResultRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentEvalResult getAgentEvalResult(long id) {
        return agentEvalResultRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentEvalResult not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentEvalResult> getAgentEvalResults(long agentEvalRunId) {
        return agentEvalResultRepository.findByAgentEvalRunId(agentEvalRunId);
    }

    @Override
    public AiAgentEvalResult updateAgentEvalResult(AiAgentEvalResult aiAgentEvalResult) {
        return agentEvalResultRepository.save(aiAgentEvalResult);
    }
}
