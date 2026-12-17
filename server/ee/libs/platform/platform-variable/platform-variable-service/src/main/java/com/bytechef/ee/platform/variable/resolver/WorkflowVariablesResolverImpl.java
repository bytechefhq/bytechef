/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.resolver;

import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.provider.VariableScopeProvider;
import com.bytechef.ee.platform.variable.service.VariableService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class WorkflowVariablesResolverImpl implements WorkflowVariablesResolver {

    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final VariableService variableService;
    private final List<VariableScopeProvider> variableScopeProviders;

    @SuppressFBWarnings("EI")
    public WorkflowVariablesResolverImpl(
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, VariableService variableService,
        List<VariableScopeProvider> variableScopeProviders) {

        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.variableService = variableService;
        this.variableScopeProviders = List.copyOf(variableScopeProviders);
    }

    @Override
    public Map<String, String> resolveForJobPrincipal(long jobPrincipalId, PlatformType type) {
        Optional<VariableScopeProvider> variableScopeProviderOptional = variableScopeProviders.stream()
            .filter(variableScopeProvider -> variableScopeProvider.getType() == type)
            .findFirst();

        if (variableScopeProviderOptional.isEmpty()) {
            return Map.of();
        }

        VariableScopeProvider variableScopeProvider = variableScopeProviderOptional.get();

        Optional<VariableScope> variableScope = variableScopeProvider.getVariableScope(jobPrincipalId);

        if (variableScope.isEmpty()) {
            return Map.of();
        }

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(type);

        long environmentId = jobPrincipalAccessor.getEnvironmentId(jobPrincipalId);

        return variableService.getVariableMap(variableScope.get(), environmentId);
    }

    @Override
    public Map<String, String> resolveForWorkflow(String workflowId, long environmentId) {
        for (VariableScopeProvider variableScopeProvider : variableScopeProviders) {
            Optional<VariableScope> variableScope = variableScopeProvider.getVariableScopeByWorkflowId(workflowId);

            if (variableScope.isPresent()) {
                return variableService.getVariableMap(variableScope.get(), environmentId);
            }
        }

        return Map.of();
    }
}
