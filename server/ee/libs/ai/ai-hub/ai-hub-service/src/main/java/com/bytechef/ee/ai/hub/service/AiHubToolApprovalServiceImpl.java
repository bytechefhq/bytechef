/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
public class AiHubToolApprovalServiceImpl implements AiHubToolApprovalService {

    private static final Logger log = LoggerFactory.getLogger(AiHubToolApprovalServiceImpl.class);

    private static final Duration DEFAULT_EXPIRY = Duration.ofHours(24);

    private final AiHubToolApprovalRepository repository;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public AiHubToolApprovalServiceImpl(AiHubToolApprovalRepository repository) {
        this(repository, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AiHubToolApprovalServiceImpl(AiHubToolApprovalRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_REQUESTED, data = {
        @AuditData(key = "approvalId", value = "#result?.id"),
        @AuditData(key = "chatId", value = "#approval.chatId"),
        @AuditData(key = "toolName", value = "#approval.toolName"),
        @AuditData(key = "requestedByUserId", value = "#approval.requestedByUserId")
    })
    public AiHubToolApproval createPending(AiHubToolApproval approval) {
        Instant now = Instant.now(clock);

        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setExpiresAt(now.plus(DEFAULT_EXPIRY));

        return repository.save(approval);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubToolApproval> findPending(long chatId) {
        return repository.findFirstByChatIdAndStatus(chatId, AiHubToolApproval.Status.PENDING.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubToolApproval> list(long chatId) {
        return repository.findAllByChatIdOrderByCreatedDateDesc(chatId);
    }

    @Override
    @Transactional(readOnly = true)
    public AiHubToolApproval get(long approvalId) {
        return repository.findById(approvalId)
            .orElseThrow(() -> new NotFoundException("AiHubToolApproval not found: " + approvalId));
    }

    @Override
    public AiHubToolApproval save(AiHubToolApproval approval) {
        return repository.save(approval);
    }

    @Override
    public int supersedePending(long chatId) {
        List<AiHubToolApproval> pendingApprovals =
            repository.findAllByChatIdAndStatus(chatId, AiHubToolApproval.Status.PENDING.ordinal());

        for (AiHubToolApproval pendingApproval : pendingApprovals) {
            pendingApproval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

            repository.save(pendingApproval);
        }

        return pendingApprovals.size();
    }

    @Override
    public void recordToolCallId(long chatId, long approvalId, String toolCallId) {
        repository.findById(approvalId)
            .filter(approval -> approval.getToolCallId() == null)
            .ifPresent(approval -> {
                if (approval.getChatId() != chatId) {
                    log.debug(
                        "Ignoring tool call {} for approval {}, which belongs to another chat than {}", toolCallId,
                        approvalId, chatId);

                    return;
                }

                approval.setToolCallId(toolCallId);

                repository.save(approval);
            });
    }
}
