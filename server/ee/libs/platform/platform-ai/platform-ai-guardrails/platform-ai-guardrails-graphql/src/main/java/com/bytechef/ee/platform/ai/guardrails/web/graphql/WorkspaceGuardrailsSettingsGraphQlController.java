/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.web.graphql;

import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.facade.WorkspaceGuardrailsSettingsFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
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
@ConditionalOnEEVersion
public class WorkspaceGuardrailsSettingsGraphQlController {

    private final WorkspaceGuardrailsSettingsFacade workspaceGuardrailsSettingsFacade;

    @SuppressFBWarnings("EI2")
    public WorkspaceGuardrailsSettingsGraphQlController(
        WorkspaceGuardrailsSettingsFacade workspaceGuardrailsSettingsFacade) {

        this.workspaceGuardrailsSettingsFacade = workspaceGuardrailsSettingsFacade;
    }

    @MutationMapping
    public WorkspaceGuardrailsSettings updateWorkspaceGuardrailsSettings(
        @Argument WorkspaceGuardrailsSettingsInput input) {

        return workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
            input.workspaceId(),
            new WorkspaceGuardrailsSettings(
                input.redactPii(), input.redactSecrets(), input.scanResponses(), input.blockedTerms(),
                input.blockingMode()));
    }

    @QueryMapping
    public @Nullable WorkspaceGuardrailsSettings workspaceGuardrailsSettings(@Argument long workspaceId) {
        return workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(workspaceId)
            .orElse(null);
    }

    public record WorkspaceGuardrailsSettingsInput(
        long workspaceId, boolean redactPii, boolean redactSecrets, boolean scanResponses, List<String> blockedTerms,
        BlockingMode blockingMode) {

        public WorkspaceGuardrailsSettingsInput {
            blockedTerms = List.copyOf(blockedTerms);
        }
    }
}
