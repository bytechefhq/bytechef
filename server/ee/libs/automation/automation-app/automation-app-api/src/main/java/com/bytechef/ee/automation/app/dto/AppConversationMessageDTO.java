/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationMessageDTO(
    String id, AppConversationMessageRole role, AppConversationMessageState state,
    @Nullable AppConversationEndReason endReason, String text) {

    public AppConversationMessageDTO(AppConversationMessage appConversationMessage) {
        this(
            appConversationMessage.getPublicId(), appConversationMessage.getRole(), appConversationMessage.getState(),
            appConversationMessage.getEndReason(), appConversationMessage.getText());
    }
}
