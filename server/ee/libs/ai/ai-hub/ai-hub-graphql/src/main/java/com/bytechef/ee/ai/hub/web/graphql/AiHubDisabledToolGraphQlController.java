/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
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
@ConditionalOnAiHub
public class AiHubDisabledToolGraphQlController {

    private final AiHubDisabledToolFacade aiHubDisabledToolFacade;

    @SuppressFBWarnings("EI")
    public AiHubDisabledToolGraphQlController(AiHubDisabledToolFacade aiHubDisabledToolFacade) {
        this.aiHubDisabledToolFacade = aiHubDisabledToolFacade;
    }

    @QueryMapping
    public List<AiHubDisabledTool> aiHubDisabledTools(
        @Argument long workspaceId, @Argument @Nullable String threadId) {

        return aiHubDisabledToolFacade.getDisabledTools(workspaceId, threadId);
    }

    @MutationMapping
    public boolean updateAiHubToolEnabled(
        @Argument long workspaceId, @Argument @Nullable String threadId, @Argument String componentName,
        @Argument @Nullable String toolName, @Argument boolean enabled) {

        aiHubDisabledToolFacade.updateEnabled(workspaceId, threadId, componentName, toolName, enabled);

        return true;
    }
}
