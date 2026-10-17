/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.exception.AiHubToolApprovalRuleErrorType;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.exception.NotFoundException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubToolApprovalRuleServiceImpl implements AiHubToolApprovalRuleService {

    private final AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalRuleServiceImpl(AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository) {
        this.aiHubToolApprovalRuleRepository = aiHubToolApprovalRuleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubToolApprovalRule> getRules(long workspaceId) {
        return aiHubToolApprovalRuleRepository.findAllByWorkspaceId(workspaceId);
    }

    @Override
    public AiHubToolApprovalRule save(AiHubToolApprovalRule aiHubToolApprovalRule) {
        return aiHubToolApprovalRuleRepository.save(aiHubToolApprovalRule);
    }

    @Override
    public void delete(long workspaceId, long ruleId) {
        AiHubToolApprovalRule aiHubToolApprovalRule = aiHubToolApprovalRuleRepository.findById(ruleId)
            .orElseThrow(() -> new NotFoundException("AiHubToolApprovalRule not found: " + ruleId,
                AiHubToolApprovalRuleErrorType.TOOL_APPROVAL_RULE_NOT_FOUND));

        if (aiHubToolApprovalRule.getWorkspaceId() != workspaceId) {
            throw new NotFoundException("AiHubToolApprovalRule not found: " + ruleId,
                AiHubToolApprovalRuleErrorType.TOOL_APPROVAL_RULE_NOT_FOUND);
        }

        aiHubToolApprovalRuleRepository.delete(aiHubToolApprovalRule);
    }
}
