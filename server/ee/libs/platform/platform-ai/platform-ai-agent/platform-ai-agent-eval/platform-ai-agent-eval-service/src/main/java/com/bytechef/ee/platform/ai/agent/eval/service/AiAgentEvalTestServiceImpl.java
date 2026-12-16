/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalTestRepository;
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
class AgentEvalTestServiceImpl implements AiAgentEvalTestService {

    private final AiAgentEvalTestRepository agentEvalTestRepository;

    AgentEvalTestServiceImpl(AiAgentEvalTestRepository agentEvalTestRepository) {
        this.agentEvalTestRepository = agentEvalTestRepository;
    }

    @Override
    public AiAgentEvalTest createAiAgentEvalTest(AiAgentEvalTest aiAgentEvalTest) {
        return agentEvalTestRepository.save(aiAgentEvalTest);
    }

    @Override
    public void deleteAiAgentEvalTest(long id) {
        agentEvalTestRepository.deleteById(id);
    }

    @Override
    public void deleteAgentEvalTestsByWorkflowId(String workflowId) {
        List<AiAgentEvalTest> tests = agentEvalTestRepository.findByWorkflowId(workflowId);

        agentEvalTestRepository.deleteAll(tests);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalTest> fetchAgentEvalTest(long id) {
        return agentEvalTestRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentEvalTest getAgentEvalTest(long id) {
        return agentEvalTestRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentEvalTest not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentEvalTest> getAgentEvalTests(String workflowId, String workflowNodeName) {
        return agentEvalTestRepository.findByWorkflowIdAndWorkflowNodeName(workflowId, workflowNodeName);
    }

    @Override
    public AiAgentEvalTest updateAiAgentEvalTest(AiAgentEvalTest aiAgentEvalTest) {
        return agentEvalTestRepository.save(aiAgentEvalTest);
    }
}
