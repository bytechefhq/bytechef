/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.facade;

import com.bytechef.ee.platform.ai.workspaceprompt.audit.WorkspaceSystemPromptAuditEvents;
import com.bytechef.ee.platform.ai.workspaceprompt.audit.WorkspaceSystemPromptAuditMapper;
import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.service.WorkspaceSystemPromptService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class WorkspaceSystemPromptFacadeImpl implements WorkspaceSystemPromptFacade {

    private final WorkspaceSystemPromptService workspaceSystemPromptService;

    @SuppressFBWarnings("EI2")
    public WorkspaceSystemPromptFacadeImpl(WorkspaceSystemPromptService workspaceSystemPromptService) {
        this.workspaceSystemPromptService = workspaceSystemPromptService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<WorkspaceSystemPrompt> fetchWorkspaceSystemPrompt(long workspaceId) {
        return workspaceSystemPromptService.fetchWorkspaceSystemPrompt(workspaceId);
    }

    @Override
    @Audited(
        event = WorkspaceSystemPromptAuditEvents.WORKSPACE_SYSTEM_PROMPT_UPDATED,
        mapper = WorkspaceSystemPromptAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<WorkspaceSystemPrompt> saveWorkspaceSystemPrompt(long workspaceId, @Nullable String prompt) {
        return workspaceSystemPromptService.saveWorkspaceSystemPrompt(workspaceId, prompt);
    }
}
