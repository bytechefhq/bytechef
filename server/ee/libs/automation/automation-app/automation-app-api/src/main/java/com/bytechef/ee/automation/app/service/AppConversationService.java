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
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConversationService {

    int countRunningAnswers(long userId);

    void deleteConversation(long conversationId);

    void deleteMessages(long conversationId);

    boolean disown(long conversationId, long userId);

    Optional<AppConversationMessage> fetchAnswer(long answerId);

    Optional<AppConversationMessage> fetchAnswerByJobId(long jobId);

    Optional<AppConversation> fetchConversation(String publicId, long appInstanceId, long userId);

    Optional<AppConversation> fetchLatestConversation(
        long appInstanceId, long userId, String agentKey, String agentWorkflowUuid);

    Optional<AppConversationMessage> fetchMessage(long conversationId, String clientMessageId);

    Optional<Long> fetchUserId(long conversationId);

    boolean finishAnswer(long answerId, AppConversationMessageState state);

    boolean finishAnswer(long answerId, AppConversationMessageState state, String text);

    List<AppConversationSummary> getConversations(long appInstanceId, long userId, String agentKey, int limit);

    List<AppConversation> getExpiredConversations(Instant lastMessageBefore, int limit);

    List<AppConversationMessage> getMessages(long conversationId, int limit);

    AppConversation getOrCreateConversation(AppConversation appConversation);

    List<AppConversation> getOwnerlessConversations(int limit);

    List<AppConversation> getPartlyDeletedConversations();

    long getQuestionId(AppConversationMessage answer);

    List<AppConversationMessage> getRunningAnswers();

    void linkJob(long answerId, long jobId);

    AppConversationMessage startAnswer(long conversationId, String clientMessageId, String text);

    boolean startDeletion(AppConversation appConversation, Instant deletionStartDate);

    boolean updateEndReason(long answerId, AppConversationEndReason endReason);

    void updateLastWaitedDate(long answerId, Instant lastWaitedDate);

    boolean updatePausedText(long answerId, String text, Instant heartbeatDate);

    boolean updateText(long answerId, String text, Instant heartbeatDate);
}
