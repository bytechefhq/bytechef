/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.service;

import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface WorkspaceGuardrailsSettingsService {

    Optional<WorkspaceGuardrailsSettings> fetchWorkspaceGuardrailsSettings(long workspaceId);

    List<WorkspaceGuardrailsSettings> getWorkspaceGuardrailsSettings();

    WorkspaceGuardrailsSettings saveWorkspaceGuardrailsSettings(
        long workspaceId, WorkspaceGuardrailsSettings settings);
}
