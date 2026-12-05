/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import com.bytechef.ee.ai.hub.chat.AiHubChat;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@FunctionalInterface
public interface AiHubContinuationStarter {

    String CONTINUATION_PREFIX = "[tool-approval #";

    Optional<String> startContinuation(AiHubToolApproval approval, AiHubChat chat, long workspaceId, String message);

    default Optional<Runnable> holdThread(String threadId) {
        return Optional.empty();
    }
}
