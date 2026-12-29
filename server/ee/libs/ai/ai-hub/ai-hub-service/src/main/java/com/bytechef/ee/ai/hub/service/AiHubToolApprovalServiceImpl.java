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
import com.bytechef.ee.ai.hub.exception.AiHubToolApprovalErrorType;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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

    private final AiHubToolApprovalRepository aiHubToolApprovalRepository;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public AiHubToolApprovalServiceImpl(AiHubToolApprovalRepository aiHubToolApprovalRepository) {
        this(aiHubToolApprovalRepository, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AiHubToolApprovalServiceImpl(AiHubToolApprovalRepository aiHubToolApprovalRepository, Clock clock) {
        this.aiHubToolApprovalRepository = aiHubToolApprovalRepository;
        this.clock = clock;
    }

    @Override
    public List<AiHubToolApproval> closePending(long chatId) {
        aiHubToolApprovalRepository.findChatIdForUpdate(chatId);

        List<AiHubToolApproval> pendingApprovals =
            aiHubToolApprovalRepository.findAllByChatIdAndStatus(chatId, AiHubToolApproval.Status.PENDING.ordinal());

        Instant now = Instant.now(clock);

        List<AiHubToolApproval> closedApprovals = new ArrayList<>(pendingApprovals.size());

        for (AiHubToolApproval pendingApproval : pendingApprovals) {
            pendingApproval.setStatus(
                pendingApproval.isExpired(now) ? AiHubToolApproval.Status.EXPIRED
                    : AiHubToolApproval.Status.SUPERSEDED);

            closedApprovals.add(aiHubToolApprovalRepository.save(pendingApproval));
        }

        return closedApprovals;
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_REQUESTED, data = {
        @AuditData(key = "approvalId", value = "#result?.id"),
        @AuditData(key = "chatId", value = "#aiHubToolApproval.chatId"),
        @AuditData(key = "toolName", value = "#aiHubToolApproval.toolName"),
        @AuditData(key = "requestedByUserId", value = "#aiHubToolApproval.requestedByUserId")
    })
    public AiHubToolApproval createPending(AiHubToolApproval aiHubToolApproval) {
        long chatId = aiHubToolApproval.getChatId();

        aiHubToolApprovalRepository.findChatIdForUpdate(chatId);

        Optional<AiHubToolApproval> pendingApproval = aiHubToolApprovalRepository.findFirstByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.PENDING.ordinal());

        if (pendingApproval.isPresent()) {
            throw new ConflictException(
                "AiHubChat " + chatId + " already has a pending tool approval",
                AiHubToolApprovalErrorType.TOOL_APPROVAL_PENDING);
        }

        Instant now = Instant.now(clock);

        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setExpiresAt(now.plus(DEFAULT_EXPIRY));

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    @Override
    public Optional<AiHubToolApproval> expirePending(long approvalId) {
        Optional<AiHubToolApproval> approvalOptional = aiHubToolApprovalRepository.findById(approvalId);

        if (approvalOptional.isEmpty()) {
            return Optional.empty();
        }

        AiHubToolApproval aiHubToolApproval = approvalOptional.get();

        aiHubToolApprovalRepository.findChatIdForUpdate(aiHubToolApproval.getChatId());

        Instant now = Instant.now(clock);

        Optional<AiHubToolApproval> lockedApprovalOptional = aiHubToolApprovalRepository.findById(approvalId)
            .filter(lockedApproval -> lockedApproval.getStatus() == AiHubToolApproval.Status.PENDING)
            .filter(lockedApproval -> lockedApproval.isExpired(now));

        if (lockedApprovalOptional.isEmpty()) {
            return Optional.empty();
        }

        AiHubToolApproval lockedApproval = lockedApprovalOptional.get();

        lockedApproval.setStatus(AiHubToolApproval.Status.EXPIRED);

        return Optional.of(aiHubToolApprovalRepository.save(lockedApproval));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubToolApproval> getExpiredPendingApprovals() {
        return aiHubToolApprovalRepository.findAllByStatusAndExpiresAtBefore(
            AiHubToolApproval.Status.PENDING.ordinal(), Instant.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPending(long chatId) {
        Instant now = Instant.now(clock);

        return aiHubToolApprovalRepository
            .findFirstByChatIdAndStatus(chatId, AiHubToolApproval.Status.PENDING.ordinal())
            .filter(aiHubToolApproval -> !aiHubToolApproval.isExpired(now))
            .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubToolApproval> list(long chatId) {
        return aiHubToolApprovalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId);
    }

    @Override
    @Transactional(readOnly = true)
    public AiHubToolApproval get(long approvalId) {
        return aiHubToolApprovalRepository.findById(approvalId)
            .orElseThrow(() -> new NotFoundException("AiHubToolApproval not found: " + approvalId,
                AiHubToolApprovalErrorType.TOOL_APPROVAL_NOT_FOUND));
    }

    @Override
    public AiHubToolApproval save(AiHubToolApproval aiHubToolApproval) {
        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    @Override
    public void recordToolCallId(long chatId, long approvalId, String toolCallId) {
        aiHubToolApprovalRepository.findById(approvalId)
            .filter(aiHubToolApproval -> aiHubToolApproval.getToolCallId() == null)
            .ifPresent(aiHubToolApproval -> {
                if (aiHubToolApproval.getChatId() != chatId) {
                    log.debug(
                        "Ignoring tool call {} for approval {}, which belongs to another chat than {}", toolCallId,
                        approvalId, chatId);

                    return;
                }

                aiHubToolApproval.setToolCallId(toolCallId);

                aiHubToolApprovalRepository.save(aiHubToolApproval);
            });
    }
}
