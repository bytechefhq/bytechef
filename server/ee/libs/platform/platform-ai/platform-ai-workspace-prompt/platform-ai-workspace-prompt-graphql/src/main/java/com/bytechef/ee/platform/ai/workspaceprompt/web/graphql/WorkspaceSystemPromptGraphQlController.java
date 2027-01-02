/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.web.graphql;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.facade.WorkspaceSystemPromptFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
public class WorkspaceSystemPromptGraphQlController {

    private final WorkspaceSystemPromptFacade workspaceSystemPromptFacade;

    @SuppressFBWarnings("EI2")
    public WorkspaceSystemPromptGraphQlController(WorkspaceSystemPromptFacade workspaceSystemPromptFacade) {
        this.workspaceSystemPromptFacade = workspaceSystemPromptFacade;
    }

    @MutationMapping
    public @Nullable WorkspaceSystemPrompt updateWorkspaceSystemPrompt(@Argument WorkspaceSystemPromptInput input) {
        return workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(input.workspaceId(), input.prompt())
            .orElse(null);
    }

    @QueryMapping
    public @Nullable WorkspaceSystemPrompt workspaceSystemPrompt(@Argument long workspaceId) {
        return workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(workspaceId)
            .orElse(null);
    }

    public record WorkspaceSystemPromptInput(long workspaceId, @Nullable String prompt) {
    }
}
