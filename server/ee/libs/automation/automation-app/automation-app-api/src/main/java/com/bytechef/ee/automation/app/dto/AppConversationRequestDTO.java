/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationRequestDTO(
    String id, AppConversationRequestKind kind, AppConversationRequestState state,
    AppConversationRequestDecider decider, @Nullable String title, @Nullable String description,
    @Nullable Instant expiresDate, boolean needsForm,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AppConversationRequestContent.Question> questions,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String formUrl) {

    public AppConversationRequestDTO {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }

    public AppConversationRequestDTO(
        AppConversationRequest appConversationRequest, AppConversationRequestContent content,
        @Nullable String formUrl) {

        this(
            appConversationRequest.getPublicId(), appConversationRequest.getKind(), appConversationRequest.getState(),
            appConversationRequest.getDecider(), content.title(), content.description(),
            appConversationRequest.getExpiresDate(), content.needsForm(), content.questions(), formUrl);
    }
}
