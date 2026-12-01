/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.AutomationProject;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AutomationProjectService {

    AutomationProject create(long projectId, @Nullable String permissionExpression);

    void delete(long projectId);

    Optional<AutomationProject> fetchAutomationProject(long projectId);

    AutomationProject getAutomationProject(long projectId);

    List<AutomationProject> getAutomationProjects();

    Set<UUID> getWorkflowMultipleCopiesAllowed(long projectId);

    Map<UUID, String> getWorkflowPermissionExpressions(long projectId);

    Set<UUID> getWorkflowReferencesNotAllowed(long projectId);

    boolean isWorkflowMultipleCopiesAllowed(long projectId, UUID workflowUuid);

    boolean isWorkflowReferencesAllowed(long projectId, UUID workflowUuid);

    void updatePermissionExpression(long projectId, @Nullable String permissionExpression);

    void updateWorkflowMultipleCopiesAllowed(long projectId, UUID workflowUuid, boolean multipleCopiesAllowed);

    void updateWorkflowReferencesAllowed(long projectId, UUID workflowUuid, boolean referencesAllowed);

    void updateWorkflowPermissionExpression(long projectId, UUID workflowUuid, @Nullable String permissionExpression);
}
