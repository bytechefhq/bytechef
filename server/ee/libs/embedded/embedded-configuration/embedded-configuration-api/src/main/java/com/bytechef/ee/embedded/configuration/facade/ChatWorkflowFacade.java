/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ChatWorkflowFacade {

    ChatWorkflowResultDTO
        build(ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String prompt);

    ChatWorkflowResultDTO delete(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken);

    ChatWorkflowResultDTO disable(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid);

    ChatWorkflowResultDTO enable(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken);

    ChatWorkflowRunTarget getRunTarget(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid);

    List<ChatWorkflowDTO> getWorkflows(ConnectedUserRun connectedUserRun, @Nullable String chatId);

    ChatWorkflowResultDTO update(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid, String change);
}
