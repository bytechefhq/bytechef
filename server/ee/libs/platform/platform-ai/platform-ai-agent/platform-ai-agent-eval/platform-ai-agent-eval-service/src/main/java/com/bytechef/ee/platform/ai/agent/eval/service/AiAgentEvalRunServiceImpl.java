/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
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
class AgentEvalRunServiceImpl implements AiAgentEvalRunService {

    private final AiAgentEvalRunRepository agentEvalRunRepository;

    AgentEvalRunServiceImpl(AiAgentEvalRunRepository agentEvalRunRepository) {
        this.agentEvalRunRepository = agentEvalRunRepository;
    }

    @Override
    public AiAgentEvalRun createAgentEvalRun(AiAgentEvalRun aiAgentEvalRun) {
        return agentEvalRunRepository.save(aiAgentEvalRun);
    }

    @Override
    public void deleteAgentEvalRun(long id) {
        agentEvalRunRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalRun> fetchAgentEvalRun(long id) {
        return agentEvalRunRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentEvalRun getAgentEvalRun(long id) {
        return agentEvalRunRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentEvalRun not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentEvalRun> getAgentEvalRuns(long agentEvalTestId) {
        return agentEvalRunRepository.findByAgentEvalTestIdOrderByCreatedDateDesc(agentEvalTestId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentEvalRun> getAgentEvalRunsByStatus(AiAgentEvalRunStatus status) {
        return agentEvalRunRepository.findByStatus(status.ordinal());
    }

    @Override
    public AiAgentEvalRun updateAgentEvalRun(AiAgentEvalRun aiAgentEvalRun) {
        return agentEvalRunRepository.save(aiAgentEvalRun);
    }
}
