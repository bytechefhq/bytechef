/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.tenant.TenantContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatAnswerTable {

    static final long ANSWER_ID = 71L;
    static final long JOB_ID = 7L;

    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final Instant createdDate;
    private final List<String> savedTexts = new ArrayList<>();
    private final List<String> tenantIds = new ArrayList<>();

    private boolean deleted;
    private @Nullable AppConversationEndReason endReason;
    private @Nullable Instant heartbeatDate;
    private AppConversationMessageState state = AppConversationMessageState.RUNNING;
    private String text = "";

    AppChatAnswerTable(Instant createdDate) {
        this.createdDate = createdDate;

        when(appConversationService.fetchAnswer(ANSWER_ID)).thenAnswer(
            invocation -> deleted ? Optional.empty() : Optional.of(read()));
        when(appConversationService.updateText(anyLong(), anyString(), any())).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return updateText(invocation.getArgument(1), invocation.getArgument(2));
        });
        when(appConversationService.updatePausedText(anyLong(), anyString(), any())).thenAnswer(
            invocation -> updateText(invocation.getArgument(1), invocation.getArgument(2)));
        when(appConversationService.updateEndReason(anyLong(), any())).thenAnswer(invocation -> {
            if (endReason == null) {
                endReason = invocation.getArgument(1);
            }

            return true;
        });
        when(appConversationService.finishAnswer(anyLong(), any())).thenAnswer(
            invocation -> finish(invocation.getArgument(1), text));
        when(appConversationService.finishAnswer(anyLong(), any(), anyString())).thenAnswer(
            invocation -> finish(invocation.getArgument(1), invocation.getArgument(2)));
    }

    void delete() {
        deleted = true;
    }

    boolean finish(AppConversationMessageState newState, String newText) {
        if (state != AppConversationMessageState.RUNNING) {
            return false;
        }

        state = newState;
        text = newText;

        return true;
    }

    AppConversationService getAppConversationService() {
        return appConversationService;
    }

    List<String> getSavedTexts() {
        return savedTexts;
    }

    List<String> getTenantIds() {
        return tenantIds;
    }

    AppConversationMessage read() {
        AppConversationMessage answer = new AppConversationMessage() {

            @Override
            public Instant getCreatedDate() {
                return createdDate;
            }
        };

        answer.setConversationId(3L);
        answer.setEndReason(endReason);
        answer.setHeartbeatDate(heartbeatDate);
        answer.setId(ANSWER_ID);
        answer.setJobId(JOB_ID);
        answer.setPublicId("m2");
        answer.setRole(AppConversationMessageRole.ASSISTANT);
        answer.setState(state);
        answer.setText(text);

        return answer;
    }

    boolean updateText(String newText, Instant newHeartbeatDate) {
        if (state != AppConversationMessageState.RUNNING) {
            return false;
        }

        heartbeatDate = newHeartbeatDate;
        text = newText;

        savedTexts.add(newText);

        return true;
    }
}
