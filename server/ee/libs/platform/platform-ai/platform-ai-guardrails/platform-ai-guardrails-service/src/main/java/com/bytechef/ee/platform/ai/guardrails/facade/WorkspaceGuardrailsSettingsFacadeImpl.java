/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.facade;

import com.bytechef.ee.platform.ai.guardrails.audit.WorkspaceGuardrailsAuditEvents;
import com.bytechef.ee.platform.ai.guardrails.audit.WorkspaceGuardrailsAuditMapper;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class WorkspaceGuardrailsSettingsFacadeImpl implements WorkspaceGuardrailsSettingsFacade {

    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService;

    @SuppressFBWarnings("EI2")
    public WorkspaceGuardrailsSettingsFacadeImpl(
        WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService) {

        this.workspaceGuardrailsSettingsService = workspaceGuardrailsSettingsService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<WorkspaceGuardrailsSettings> fetchWorkspaceGuardrailsSettings(long workspaceId) {
        return workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(workspaceId);
    }

    @Override
    @Audited(
        event = WorkspaceGuardrailsAuditEvents.WORKSPACE_GUARDRAILS_UPDATED,
        mapper = WorkspaceGuardrailsAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public WorkspaceGuardrailsSettings saveWorkspaceGuardrailsSettings(
        long workspaceId, WorkspaceGuardrailsSettings settings) {

        return workspaceGuardrailsSettingsService.saveWorkspaceGuardrailsSettings(workspaceId, settings);
    }
}
