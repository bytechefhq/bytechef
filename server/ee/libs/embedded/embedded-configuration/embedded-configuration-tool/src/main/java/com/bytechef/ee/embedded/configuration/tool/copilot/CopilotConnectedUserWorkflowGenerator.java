/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.service.CopilotWorkflowGenerator;
import com.bytechef.ee.embedded.configuration.generator.ConnectedUserWorkflowGenerator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCopilot
@ConditionalOnEEVersion
public class CopilotConnectedUserWorkflowGenerator implements ConnectedUserWorkflowGenerator {

    private final CopilotWorkflowGenerator copilotWorkflowGenerator;

    @SuppressFBWarnings("EI")
    public CopilotConnectedUserWorkflowGenerator(CopilotWorkflowGenerator copilotWorkflowGenerator) {
        this.copilotWorkflowGenerator = copilotWorkflowGenerator;
    }

    @Override
    public void generateWorkflow(
        String workflowId, long projectId, long environmentId, String prompt, @Nullable String systemPrompt,
        Set<String> allowedComponentNames) {

        copilotWorkflowGenerator.generateWorkflow(
            workflowId, projectId, environmentId, prompt, systemPrompt, allowedComponentNames);
    }
}
