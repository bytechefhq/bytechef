/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConfirmationTokenService {

    String issue(Subject subject, Action action, String signingSecret);

    void verify(@Nullable String token, Subject subject, Action action, String signingSecret);

    enum Action {
        DELETE, ENABLE
    }

    record Subject(String workflowUuid, long connectedUserId, String chatId, String revision) {
    }
}
