/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConversationFacade {

    AppConversationMessageDTO answerRequest(
        String conversationId, String requestId, AppChatRequestDecision appChatRequestDecision);

    void deleteConversation(String conversationId);

    AppChatDTO getChat(String agentKey);

    AppConversationDTO getConversation(String conversationId);

    List<AppConversationSummaryDTO> getConversations(String agentKey);

    Runnable listen(String conversationId, AppChatListener appChatListener);

    void requireConversation(String agentKey, String conversationId);

    AppConversationMessageDTO sendMessage(
        String agentKey, String conversationId, String clientMessageId, String text, List<String> fileIds);

    void stopAnswer(String conversationId);
}
