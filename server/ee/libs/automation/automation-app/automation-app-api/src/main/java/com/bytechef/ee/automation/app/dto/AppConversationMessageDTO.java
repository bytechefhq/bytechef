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
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationMessageDTO(
    String id, AppConversationMessageRole role, AppConversationMessageState state,
    @Nullable AppConversationEndReason endReason, String text,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AppChatFileDTO> files,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AppConversationRequestDTO> requests) {

    public AppConversationMessageDTO {
        files = files == null ? List.of() : List.copyOf(files);
        requests = requests == null ? List.of() : List.copyOf(requests);
    }

    public AppConversationMessageDTO(AppConversationMessage appConversationMessage) {
        this(appConversationMessage, List.of(), List.of());
    }

    public AppConversationMessageDTO(
        AppConversationMessage appConversationMessage, List<AppChatFileDTO> files,
        List<AppConversationRequestDTO> requests) {

        this(
            appConversationMessage.getPublicId(), appConversationMessage.getRole(), appConversationMessage.getState(),
            appConversationMessage.getEndReason(), appConversationMessage.getText(), files,
            requests);
    }
}
