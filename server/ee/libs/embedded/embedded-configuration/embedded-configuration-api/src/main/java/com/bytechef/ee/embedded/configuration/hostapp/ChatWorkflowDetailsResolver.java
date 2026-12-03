/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ChatWorkflowDetailsResolver {

    Optional<ChatWorkflowReference> fetchChatWorkflow(ConnectedUserRun connectedUserRun, String workflowUuid);

    Optional<ChatWorkflowRunTarget> fetchRunTarget(ChatWorkflowReference chatWorkflowReference);

    List<ChatWorkflowReference> getChatWorkflows(ConnectedUserRun connectedUserRun);

    ChatWorkflowDetails getDetails(ChatWorkflowReference chatWorkflowReference);
}
