/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConfirmationTokenService {

    String issue(Subject subject, Action action);

    void verify(@Nullable String token, Subject subject, Action action);

    enum Action {
        DELETE, ENABLE
    }

    record Subject(String workflowUuid, long connectedUserId, String group, String revision) {
    }
}
