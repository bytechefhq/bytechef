/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppConversationMessageRepository;
import com.bytechef.ee.automation.app.repository.AppConversationRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppConversationServiceImpl implements AppConversationService {

    private final AppConversationMessageRepository appConversationMessageRepository;
    private final AppConversationRepository appConversationRepository;

    @SuppressFBWarnings("EI")
    public AppConversationServiceImpl(
        AppConversationMessageRepository appConversationMessageRepository,
        AppConversationRepository appConversationRepository) {

        this.appConversationMessageRepository = appConversationMessageRepository;
        this.appConversationRepository = appConversationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public int countRunningAnswers(long userId) {
        return appConversationMessageRepository.countRunningByUserId(userId);
    }

    @Override
    public void deleteConversation(long conversationId) {
        appConversationRepository.deleteById(conversationId);
    }

    @Override
    public void deleteMessages(long conversationId) {
        appConversationMessageRepository.deleteAllByConversationId(conversationId);
    }

    @Override
    public boolean disown(long conversationId, long userId) {
        return appConversationRepository.clearUserId(conversationId, userId) == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversationMessage> fetchAnswer(long answerId) {
        return appConversationMessageRepository.findById(answerId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversationMessage> fetchAnswerByJobId(long jobId) {
        return appConversationMessageRepository.findByJobId(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversation> fetchConversation(String publicId, long appInstanceId, long userId) {
        return appConversationRepository.findByPublicId(publicId)
            .filter(appConversation -> isOpenFor(appConversation, appInstanceId, userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversation> fetchLatestConversation(
        long appInstanceId, long userId, String agentKey, String agentWorkflowUuid) {

        return appConversationRepository.findLatest(appInstanceId, userId, agentKey, agentWorkflowUuid);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversationMessage> fetchMessage(long conversationId, String clientMessageId) {
        return appConversationMessageRepository.findByConversationIdAndClientMessageId(
            conversationId, clientMessageId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> fetchUserId(long conversationId) {
        return appConversationRepository.findById(conversationId)
            .map(AppConversation::getUserId);
    }

    @Override
    public boolean finishAnswer(long answerId, AppConversationMessageState state) {
        int updatedRows = appConversationMessageRepository.updateState(answerId, state.ordinal(), Instant.now());

        return clearRunningMessage(answerId, updatedRows);
    }

    @Override
    public boolean finishAnswer(long answerId, AppConversationMessageState state, String text) {
        int updatedRows = appConversationMessageRepository.updateStateAndText(
            answerId, state.ordinal(), withoutNul(text), Instant.now());

        return clearRunningMessage(answerId, updatedRows);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationSummary> getConversations(
        long appInstanceId, long userId, String agentKey, int limit) {

        return appConversationRepository.findSummaries(appInstanceId, userId, agentKey, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversation> getExpiredConversations(Instant lastMessageBefore, int limit) {
        return appConversationRepository.findAllExpired(lastMessageBefore, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationMessage> getMessages(long conversationId, int limit) {
        List<AppConversationMessage> messages = appConversationMessageRepository.findNewest(conversationId, limit);

        return messages.reversed();
    }

    @Override
    public AppConversation getOrCreateConversation(AppConversation appConversation) {
        Optional<AppConversation> storedConversationOptional = appConversationRepository.findByPublicId(
            appConversation.getPublicId());

        if (storedConversationOptional.isEmpty()) {
            return appConversationRepository.save(appConversation);
        }

        AppConversation storedConversation = storedConversationOptional.get();

        if (!isOpenFor(storedConversation, appConversation.getAppInstanceId(), appConversation.getUserId()) ||
            !Objects.equals(storedConversation.getAgentKey(), appConversation.getAgentKey()) ||
            !Objects.equals(storedConversation.getAgentWorkflowUuid(), appConversation.getAgentWorkflowUuid())) {

            throw newConversationNotFoundException();
        }

        return storedConversation;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversation> getOwnerlessConversations(int limit) {
        return appConversationRepository.findAllOwnerless(limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversation> getPartlyDeletedConversations() {
        return appConversationRepository.findAllPartlyDeleted();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationMessage> getRunningAnswers() {
        return appConversationMessageRepository.findAllRunning();
    }

    @Override
    @Transactional(readOnly = true)
    public long getQuestionId(AppConversationMessage answer) {
        return appConversationMessageRepository.findQuestionId(answer.getConversationId(), answer.getId())
            .orElseThrow(() -> new IllegalStateException("Answer %s has no question".formatted(answer.getId())));
    }

    @Override
    public void linkJob(long answerId, long jobId) {
        if (appConversationMessageRepository.updateJobId(answerId, jobId) == 0) {
            throw new IllegalStateException("Answer %s takes no job".formatted(answerId));
        }
    }

    @Override
    public AppConversationMessage startAnswer(long conversationId, String clientMessageId, String text) {
        AppConversation appConversation = fetchOwnedConversation(conversationId)
            .orElseThrow(AppConversationServiceImpl::newConversationNotFoundException);

        if (appConversation.getRunningMessageId() != null) {
            throw newAnswerRunningException(null);
        }

        AppConversationMessage question = newMessage(
            conversationId, AppConversationMessageRole.USER, AppConversationMessageState.COMPLETED, text);

        appConversationMessageRepository.save(question);

        AppConversationMessage answer = newMessage(
            conversationId, AppConversationMessageRole.ASSISTANT, AppConversationMessageState.RUNNING, "");

        answer.setClientMessageId(clientMessageId);

        AppConversationMessage savedAnswer = appConversationMessageRepository.save(answer);

        appConversation.setLastMessageDate(Instant.now());
        appConversation.setRunningMessageId(savedAnswer.getId());

        try {
            appConversationRepository.save(appConversation);
        } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
            if (fetchOwnedConversation(conversationId).isEmpty()) {
                throw newConversationNotFoundException();
            }

            throw newAnswerRunningException(optimisticLockingFailureException);
        }

        return savedAnswer;
    }

    @Override
    public boolean startDeletion(AppConversation appConversation, Instant deletionStartDate) {
        return appConversationRepository.updateDeletionStartDate(
            appConversation.getId(), appConversation.getVersion(), deletionStartDate) == 1;
    }

    @Override
    public boolean updateEndReason(long answerId, AppConversationEndReason endReason) {
        return appConversationMessageRepository.updateEndReason(answerId, endReason.ordinal()) == 1;
    }

    @Override
    public void updateLastWaitedDate(long answerId, Instant lastWaitedDate) {
        appConversationMessageRepository.updateLastWaitedDate(answerId, lastWaitedDate);
    }

    @Override
    public boolean updatePausedText(long answerId, String text, Instant heartbeatDate) {
        return appConversationMessageRepository.updatePausedText(
            answerId, withoutNul(text), text.length(), heartbeatDate) == 1;
    }

    @Override
    public boolean updateText(long answerId, String text, Instant heartbeatDate) {
        return appConversationMessageRepository.updateText(answerId, withoutNul(text), heartbeatDate) == 1;
    }

    private boolean clearRunningMessage(long answerId, int updatedRows) {
        if (updatedRows == 0) {
            return false;
        }

        appConversationRepository.clearRunningMessage(answerId);

        return true;
    }

    private Optional<AppConversation> fetchOwnedConversation(long conversationId) {
        return appConversationRepository.findById(conversationId)
            .filter(appConversation -> appConversation.getDeletionStartDate() == null)
            .filter(appConversation -> appConversation.getUserId() != null);
    }

    private static boolean isOpenFor(
        AppConversation appConversation, @Nullable Long appInstanceId, @Nullable Long userId) {

        return appConversation.getDeletionStartDate() == null && appInstanceId != null && userId != null &&
            Objects.equals(appConversation.getAppInstanceId(), appInstanceId) &&
            Objects.equals(appConversation.getUserId(), userId);
    }

    private static ConfigurationException newAnswerRunningException(@Nullable Throwable cause) {
        return new ConfigurationException(
            "Wait until the running answer is finished", cause, AppErrorType.APP_CHAT_ANSWER_RUNNING);
    }

    private static ConfigurationException newConversationNotFoundException() {
        return new ConfigurationException("Conversation not found", AppErrorType.APP_CONVERSATION_NOT_FOUND);
    }

    private static AppConversationMessage newMessage(
        long conversationId, AppConversationMessageRole role, AppConversationMessageState state, String text) {

        AppConversationMessage message = new AppConversationMessage();

        message.setConversationId(conversationId);
        message.setPublicId(String.valueOf(UUID.randomUUID()));
        message.setRole(role);
        message.setState(state);
        message.setText(withoutNul(text));

        return message;
    }

    private static String withoutNul(String text) {
        return text.replace('\u0000', '?');
    }
}
