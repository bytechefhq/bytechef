/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.resolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.provider.VariableScopeProvider;
import com.bytechef.ee.platform.variable.service.VariableService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 */
class WorkflowVariablesResolverTest {

    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private VariableScopeProvider automationProvider;
    private VariableService variableService;
    private WorkflowVariablesResolverImpl resolver;

    @BeforeEach
    void beforeEach() {
        jobPrincipalAccessorRegistry = mock(JobPrincipalAccessorRegistry.class);
        automationProvider = mock(VariableScopeProvider.class);
        variableService = mock(VariableService.class);

        when(automationProvider.getType()).thenReturn(PlatformType.AUTOMATION);

        resolver = new WorkflowVariablesResolverImpl(
            jobPrincipalAccessorRegistry, variableService, List.of(automationProvider));
    }

    @Test
    void testResolveForJobPrincipalUsesProviderScopeAndAccessorEnvironment() {
        JobPrincipalAccessor accessor = mock(JobPrincipalAccessor.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION)).thenReturn(accessor);
        when(accessor.getEnvironmentId(42L)).thenReturn(2L);
        when(automationProvider.getVariableScope(42L)).thenReturn(Optional.of(VariableScope.workspace(7L)));
        when(variableService.getVariableMap(VariableScope.workspace(7L), 2L)).thenReturn(Map.of("A", "1"));

        assertThat(resolver.resolveForJobPrincipal(42L, PlatformType.AUTOMATION)).containsExactly(Map.entry("A", "1"));
    }

    @Test
    void testResolveForJobPrincipalIsEmptyWithoutProviderForType() {
        assertThat(resolver.resolveForJobPrincipal(42L, PlatformType.EMBEDDED)).isEmpty();
    }

    @Test
    void testResolveForJobPrincipalIsEmptyWhenProviderScopeIsEmpty() {
        when(automationProvider.getVariableScope(42L)).thenReturn(Optional.empty());

        assertThat(resolver.resolveForJobPrincipal(42L, PlatformType.AUTOMATION)).isEmpty();
    }

    @Test
    void testResolveForWorkflowAsksEveryProvider() {
        when(automationProvider.getVariableScopeByWorkflowId("wf"))
            .thenReturn(Optional.of(VariableScope.workspace(7L)));
        when(variableService.getVariableMap(VariableScope.workspace(7L), 0L)).thenReturn(Map.of("B", "2"));

        assertThat(resolver.resolveForWorkflow("wf", 0L)).containsExactly(Map.entry("B", "2"));
    }

    @Test
    void testResolveForWorkflowIsEmptyWhenNoProviderClaimsTheWorkflow() {
        when(automationProvider.getVariableScopeByWorkflowId("wf")).thenReturn(Optional.empty());

        assertThat(resolver.resolveForWorkflow("wf", 0L)).isEmpty();
    }

    @Test
    void testResolveForWorkflowPropagatesProviderFailure() {
        when(automationProvider.getVariableScopeByWorkflowId("wf")).thenThrow(new IllegalStateException("boom"));

        assertThatThrownBy(() -> resolver.resolveForWorkflow("wf", 0L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("boom");
    }

    @Test
    void testResolveForWorkflowPropagatesVariableServiceFailure() {
        when(automationProvider.getVariableScopeByWorkflowId("wf"))
            .thenReturn(Optional.of(VariableScope.workspace(7L)));
        when(variableService.getVariableMap(VariableScope.workspace(7L), 0L))
            .thenThrow(new IllegalStateException("database unavailable"));

        assertThatThrownBy(() -> resolver.resolveForWorkflow("wf", 0L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("database unavailable");
    }

    @Test
    void testResolveForJobPrincipalPropagatesAccessorFailure() {
        when(automationProvider.getVariableScope(42L)).thenReturn(Optional.of(VariableScope.workspace(7L)));
        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenThrow(new IllegalArgumentException("no accessor"));

        assertThatThrownBy(() -> resolver.resolveForJobPrincipal(42L, PlatformType.AUTOMATION))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("no accessor");
    }

    @Test
    void testResolveForWorkflowUsesTheFirstProviderThatClaimsTheWorkflow() {
        VariableScopeProvider embeddedProvider = mock(VariableScopeProvider.class);

        when(embeddedProvider.getType()).thenReturn(PlatformType.EMBEDDED);
        when(automationProvider.getVariableScopeByWorkflowId("wf"))
            .thenReturn(Optional.of(VariableScope.workspace(7L)));
        when(embeddedProvider.getVariableScopeByWorkflowId("wf")).thenReturn(Optional.of(VariableScope.workspace(8L)));
        when(variableService.getVariableMap(VariableScope.workspace(7L), 0L)).thenReturn(Map.of("A", "1"));

        WorkflowVariablesResolverImpl orderedResolver = new WorkflowVariablesResolverImpl(
            jobPrincipalAccessorRegistry, variableService, List.of(automationProvider, embeddedProvider));

        assertThat(orderedResolver.resolveForWorkflow("wf", 0L)).containsExactly(Map.entry("A", "1"));
    }
}
