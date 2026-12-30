/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppConversationMessageRepository;
import com.bytechef.ee.automation.app.repository.AppConversationRepository;
import com.bytechef.exception.ConfigurationException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppConversationServiceTest {

    @Mock
    private AppConversationMessageRepository appConversationMessageRepository;

    @Mock
    private AppConversationRepository appConversationRepository;

    private AppConversationService appConversationService;

    @BeforeEach
    void beforeEach() {
        appConversationService = new AppConversationServiceImpl(
            appConversationMessageRepository, appConversationRepository);

        when(appConversationMessageRepository.save(any(AppConversationMessage.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(appConversationRepository.save(any(AppConversation.class)))
            .thenThrow(new OptimisticLockingFailureException("changed"));
    }

    @Test
    void testMessageThatLosesAgainstTheDeletionFindsNoConversation() {
        assertThat(startAnswerWhenChangedTo(null)).isEqualTo(AppErrorType.APP_CONVERSATION_NOT_FOUND.getErrorKey());
    }

    @Test
    void testMessageThatLosesAgainstAnotherOneWaits() {
        assertThat(startAnswerWhenChangedTo(1L)).isEqualTo(AppErrorType.APP_CHAT_ANSWER_RUNNING.getErrorKey());
    }

    private static AppConversation newConversation(@Nullable Long userId) {
        AppConversation appConversation = new AppConversation();

        appConversation.setUserId(userId);

        return appConversation;
    }

    private int startAnswerWhenChangedTo(@Nullable Long userId) {
        when(appConversationRepository.findById(5L))
            .thenReturn(Optional.of(newConversation(1L)), Optional.of(newConversation(userId)));

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> appConversationService.startAnswer(5L, "id", "Hello"));

        return configurationException.getErrorKey();
    }
}
