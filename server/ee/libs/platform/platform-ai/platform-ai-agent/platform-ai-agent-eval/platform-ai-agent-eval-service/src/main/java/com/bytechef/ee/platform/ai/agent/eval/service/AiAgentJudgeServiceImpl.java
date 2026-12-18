/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentJudgeRepository;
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
class AgentJudgeServiceImpl implements AiAgentJudgeService {

    private final AiAgentJudgeRepository agentJudgeRepository;

    AgentJudgeServiceImpl(AiAgentJudgeRepository agentJudgeRepository) {
        this.agentJudgeRepository = agentJudgeRepository;
    }

    @Override
    public AiAgentJudge createAiAgentJudge(AiAgentJudge agentJudge) {
        return agentJudgeRepository.save(agentJudge);
    }

    @Override
    public void deleteAiAgentJudge(long id) {
        agentJudgeRepository.deleteById(id);
    }

    @Override
    public void deleteAgentJudgesByWorkflowId(String workflowId) {
        List<AiAgentJudge> judges = agentJudgeRepository.findByWorkflowId(workflowId);

        agentJudgeRepository.deleteAll(judges);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentJudge getAgentJudge(long id) {
        return agentJudgeRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentJudge not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentJudge> getAgentJudges(String workflowId, String workflowNodeName) {
        return agentJudgeRepository.findByWorkflowIdAndWorkflowNodeName(workflowId, workflowNodeName);
    }

    @Override
    public AiAgentJudge updateAiAgentJudge(AiAgentJudge agentJudge) {
        return agentJudgeRepository.save(agentJudge);
    }
}
