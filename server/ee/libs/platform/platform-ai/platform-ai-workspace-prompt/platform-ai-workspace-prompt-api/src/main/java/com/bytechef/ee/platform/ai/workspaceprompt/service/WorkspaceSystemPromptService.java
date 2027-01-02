/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.service;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface WorkspaceSystemPromptService {

    Optional<WorkspaceSystemPrompt> fetchWorkspaceSystemPrompt(long workspaceId);

    Optional<WorkspaceSystemPrompt> saveWorkspaceSystemPrompt(long workspaceId, @Nullable String prompt);
}
