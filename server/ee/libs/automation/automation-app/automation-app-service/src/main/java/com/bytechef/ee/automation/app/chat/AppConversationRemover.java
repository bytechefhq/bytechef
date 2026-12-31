/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppConversationRemover {

    private static final Logger log = LoggerFactory.getLogger(AppConversationRemover.class);

    private static final String CONVERSATION_ID = "conversationId";
    private static final String DELETE_CONVERSATION = "deleteConversation";
    private static final Duration MEMORY_TIME_LIMIT = Duration.ofDays(7);

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final AppChatFileStore appChatFileStore;
    private final AppConversationService appConversationService;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public AppConversationRemover(
        ActionDefinitionFacade actionDefinitionFacade, AppChatFileStore appChatFileStore,
        AppConversationService appConversationService) {

        this(actionDefinitionFacade, appChatFileStore, appConversationService, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AppConversationRemover(
        ActionDefinitionFacade actionDefinitionFacade, AppChatFileStore appChatFileStore,
        AppConversationService appConversationService, Clock clock) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.appChatFileStore = appChatFileStore;
        this.appConversationService = appConversationService;
        this.clock = clock;
    }

    public boolean remove(AppConversation appConversation) {
        long conversationId = appConversation.getId();
        Instant deletionStartDate = appConversation.getDeletionStartDate();
        Instant now = Instant.now(clock);

        if (deletionStartDate == null) {
            if (!appConversationService.startDeletion(appConversation, now)) {
                return false;
            }

            deletionStartDate = now;
        }

        appChatFileStore.deleteConversationFiles(conversationId);

        try {
            deleteMemory(appConversation);
        } catch (RuntimeException runtimeException) {
            if (deletionStartDate.isAfter(now.minus(MEMORY_TIME_LIMIT))) {
                log.warn(
                    "Could not delete the memory of app conversation {}, it is tried again", conversationId,
                    runtimeException);

                appConversationService.deleteMessages(conversationId);

                return false;
            }

            log.warn(
                "The memory of app conversation {} could not be deleted for {} days and stays in the store",
                conversationId, MEMORY_TIME_LIMIT.toDays(), runtimeException);
        }

        appConversationService.deleteConversation(conversationId);

        return true;
    }

    private void deleteMemory(AppConversation appConversation) {
        String memoryKey = appConversation.getMemoryKey();
        Integer memoryVersion = appConversation.getMemoryVersion();

        if (memoryKey == null || memoryVersion == null) {
            return;
        }

        SecurityUtils.runAsSystem(
            () -> actionDefinitionFacade.executePerform(
                AiAgentConstants.CHAT_MEMORY_COMPONENT, memoryVersion, DELETE_CONVERSATION, null, null, null, null,
                null,
                Map.of(CONVERSATION_ID, memoryKey), Map.of(), Map.of(), null, PlatformType.AUTOMATION, false, null,
                null,
                null));
    }
}
