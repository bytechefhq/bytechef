/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentJudgeVerdictRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
class AgentJudgeVerdictServiceImpl implements AiAgentJudgeVerdictService {

    private final AiAgentJudgeVerdictRepository agentJudgeVerdictRepository;

    AgentJudgeVerdictServiceImpl(AiAgentJudgeVerdictRepository agentJudgeVerdictRepository) {
        this.agentJudgeVerdictRepository = agentJudgeVerdictRepository;
    }

    @Override
    public AiAgentJudgeVerdict createAgentJudgeVerdict(AiAgentJudgeVerdict agentJudgeVerdict) {
        return agentJudgeVerdictRepository.save(agentJudgeVerdict);
    }

    @Override
    public void deleteAgentJudgeVerdict(long id) {
        agentJudgeVerdictRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentJudgeVerdict getAgentJudgeVerdict(long id) {
        return agentJudgeVerdictRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentJudgeVerdict not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentJudgeVerdict> getAgentJudgeVerdicts(long agentEvalResultId) {
        return agentJudgeVerdictRepository.findByAgentEvalResultId(agentEvalResultId);
    }
}
