/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.facade;

import com.bytechef.ee.platform.variable.audit.VariableAuditEvents;
import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.service.VariableService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 */
@Service
@ConditionalOnEEVersion
public class WorkspaceVariableFacadeImpl implements WorkspaceVariableFacade {

    private final VariableService variableService;

    @SuppressFBWarnings("EI")
    public WorkspaceVariableFacadeImpl(VariableService variableService) {
        this.variableService = variableService;
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_CREATED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#result?.id"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'VARIABLE_MANAGE')")
    public Variable createWorkspaceVariable(long workspaceId, long environmentId, String name, String value) {
        return variableService.create(VariableScope.workspace(workspaceId), environmentId, name, value);
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_DELETED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#id")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'VARIABLE_MANAGE')")
    public void deleteWorkspaceVariable(long workspaceId, long environmentId, long id) {
        variableService.delete(VariableScope.workspace(workspaceId), environmentId, id);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'VARIABLE_VIEW')")
    public List<Variable> getWorkspaceVariables(long workspaceId, long environmentId) {
        return variableService.getVariables(VariableScope.workspace(workspaceId), environmentId);
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_UPDATED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#id"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'VARIABLE_MANAGE')")
    public Variable updateWorkspaceVariable(
        long workspaceId, long environmentId, long id, String name, String value) {

        return variableService.update(VariableScope.workspace(workspaceId), environmentId, id, name, value);
    }
}
