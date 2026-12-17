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
public class EmbeddedVariableFacadeImpl implements EmbeddedVariableFacade {

    private final VariableService variableService;

    @SuppressFBWarnings("EI")
    public EmbeddedVariableFacadeImpl(VariableService variableService) {
        this.variableService = variableService;
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_CREATED, data = {
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#result?.id"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("isTenantAdmin()")
    public Variable createEmbeddedVariable(long environmentId, String name, String value) {
        return variableService.create(VariableScope.embedded(), environmentId, name, value);
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_DELETED, data = {
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#id")
    })
    @PreAuthorize("isTenantAdmin()")
    public void deleteEmbeddedVariable(long environmentId, long id) {
        variableService.delete(VariableScope.embedded(), environmentId, id);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<Variable> getEmbeddedVariables(long environmentId) {
        return variableService.getVariables(VariableScope.embedded(), environmentId);
    }

    @Override
    @Audited(event = VariableAuditEvents.VARIABLE_UPDATED, data = {
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "variableId", value = "#id"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("isTenantAdmin()")
    public Variable updateEmbeddedVariable(long environmentId, long id, String name, String value) {
        return variableService.update(VariableScope.embedded(), environmentId, id, name, value);
    }
}
