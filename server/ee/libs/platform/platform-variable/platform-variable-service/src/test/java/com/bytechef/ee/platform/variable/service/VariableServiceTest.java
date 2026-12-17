/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.type;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.exception.VariableErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @version ee
 */
class VariableServiceTest {

    private PropertyService propertyService;
    private VariableServiceImpl variableService;

    @BeforeEach
    void beforeEach() {
        propertyService = mock(PropertyService.class);
        variableService = new VariableServiceImpl(propertyService);
    }

    @Test
    void testGetVariablesMapsWorkspaceScopeRows() {
        Property property = property(11L, "variable.API_URL", "https://api", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(property));

        List<Variable> variables = variableService.getVariables(VariableScope.workspace(7L), 1L);

        assertThat(variables).hasSize(1);
        assertThat(variables.getFirst()
            .name()).isEqualTo("API_URL");
        assertThat(variables.getFirst()
            .value()).isEqualTo("https://api");
        assertThat(variables.getFirst()
            .id()).isEqualTo(11L);
    }

    @Test
    void testGetVariableMapUsesEmbeddedScopeWithNullScopeId() {
        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.EMBEDDED, null, 2L))
            .thenReturn(List.of(property(1L, "variable.REGION", "eu", Property.Scope.EMBEDDED, null, 2)));

        Map<String, String> map = variableService.getVariableMap(VariableScope.embedded(), 2L);

        assertThat(map).containsExactly(Map.entry("REGION", "eu"));
    }

    @Test
    void testCreateStoresPrefixedKeyInWorkspaceScope() {
        Property property = property(5L, "variable.API_URL", "https://api", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.tryCreateProperty(
            "variable.API_URL", Map.of("value", "https://api"), Property.Scope.WORKSPACE, 7L, 1L))
                .thenReturn(Optional.of(property));

        Variable variable = variableService.create(VariableScope.workspace(7L), 1L, "API_URL", "https://api");

        assertThat(variable.id()).isEqualTo(5L);
        assertThat(variable.name()).isEqualTo("API_URL");
    }

    @Test
    void testCreateRejectsExistingNameInWorkspaceScope() {
        when(propertyService.tryCreateProperty(
            "variable.API_URL", Map.of("value", "x"), Property.Scope.WORKSPACE, 7L, 1L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> variableService.create(VariableScope.workspace(7L), 1L, "API_URL", "x"))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());
    }

    @Test
    void testCreateRejectsExistingNameInEmbeddedScope() {
        when(propertyService.tryCreateProperty(
            "variable.API_URL", Map.of("value", "x"), Property.Scope.EMBEDDED, null, 2L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> variableService.create(VariableScope.embedded(), 2L, "API_URL", "x"))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());
    }

    @Test
    void testCreateRejectsInvalidName() {
        assertThatThrownBy(() -> variableService.create(VariableScope.workspace(7L), 1L, "1bad", "x"))
            .isInstanceOf(ConfigurationException.class);

        verifyNoInteractions(propertyService);
    }

    @Test
    void testUpdateRenamesTheExistingRowInPlace() {
        Property existingProperty = property(5L, "variable.OLD", "a", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(existingProperty));
        when(propertyService.tryUpdateProperty(existingProperty, "variable.NEW", Map.of("value", "b")))
            .thenReturn(Optional.of(property(5L, "variable.NEW", "b", Property.Scope.WORKSPACE, 7L, 1)));

        Variable variable = variableService.update(VariableScope.workspace(7L), 1L, 5L, "NEW", "b");

        assertThat(variable.id()).isEqualTo(5L);
        assertThat(variable.name()).isEqualTo("NEW");
        assertThat(variable.value()).isEqualTo("b");

        verify(propertyService, never()).delete(any(), any(), any(), any());
        verify(propertyService, never()).tryCreateProperty(any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateRejectsRenameOntoAnExistingName() {
        Property existingProperty = property(5L, "variable.OLD", "a", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(existingProperty));
        when(propertyService.tryUpdateProperty(existingProperty, "variable.NEW", Map.of("value", "b")))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> variableService.update(VariableScope.workspace(7L), 1L, 5L, "NEW", "b"))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());
    }

    @Test
    void testUpdateOfAConcurrentlyDeletedVariableReportsNotFound() {
        Property existingProperty = property(5L, "variable.SAME", "a", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(existingProperty));
        when(propertyService.tryUpdateProperty(existingProperty, "variable.SAME", Map.of("value", "b")))
            .thenThrow(new OptimisticLockingFailureException("row is gone"));

        assertThatThrownBy(() -> variableService.update(VariableScope.workspace(7L), 1L, 5L, "SAME", "b"))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());
    }

    @Test
    void testUnknownEnvironmentIsRejectedEverywhere() {
        VariableScope scope = VariableScope.workspace(7L);

        for (long environmentId : new long[] {
            -1L, 3L, 42L
        }) {
            assertThatThrownBy(() -> variableService.getVariables(scope, environmentId))
                .asInstanceOf(type(ConfigurationException.class))
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(VariableErrorType.VARIABLE_ENVIRONMENT_INVALID.getErrorKey());
            assertThatThrownBy(() -> variableService.create(scope, environmentId, "A", "1"))
                .isInstanceOf(ConfigurationException.class);
            assertThatThrownBy(() -> variableService.update(scope, environmentId, 5L, "A", "1"))
                .isInstanceOf(ConfigurationException.class);
            assertThatThrownBy(() -> variableService.delete(scope, environmentId, 5L))
                .isInstanceOf(ConfigurationException.class);
        }

        verifyNoInteractions(propertyService);
    }

    @Test
    void testGetVariablesSortsNamesCaseInsensitively() {
        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(
                property(1L, "variable.beta", "b", Property.Scope.WORKSPACE, 7L, 1),
                property(2L, "variable.Alpha", "a", Property.Scope.WORKSPACE, 7L, 1),
                property(3L, "variable.GAMMA", "c", Property.Scope.WORKSPACE, 7L, 1)));

        List<Variable> variables = variableService.getVariables(VariableScope.workspace(7L), 1L);

        assertThat(variables).extracting(Variable::name)
            .containsExactly("Alpha", "beta", "GAMMA");
    }

    @Test
    void testUpdateAndDeleteRejectIdOutsideScope() {
        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of());

        assertThatThrownBy(() -> variableService.update(VariableScope.workspace(7L), 1L, 99L, "X", "y"))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());
        assertThatThrownBy(() -> variableService.delete(VariableScope.workspace(7L), 1L, 99L))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());
    }

    @Test
    void testDeleteRemovesTheCheckedRowById() {
        Property existingProperty = property(5L, "variable.GONE", "a", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(existingProperty));

        variableService.delete(VariableScope.workspace(7L), 1L, 5L);

        verify(propertyService).deleteProperty(existingProperty);
        verify(propertyService, never()).delete(any(), any(), any(), any());
    }

    @Test
    void testDeleteOfAConcurrentlyChangedVariableReportsNotFound() {
        Property existingProperty = property(5L, "variable.GONE", "a", Property.Scope.WORKSPACE, 7L, 1);

        when(propertyService.getPropertiesByKeyPrefix("variable.", Property.Scope.WORKSPACE, 7L, 1L))
            .thenReturn(List.of(existingProperty));
        doThrow(new OptimisticLockingFailureException("row changed"))
            .when(propertyService)
            .deleteProperty(existingProperty);

        assertThatThrownBy(() -> variableService.delete(VariableScope.workspace(7L), 1L, 5L))
            .asInstanceOf(type(ConfigurationException.class))
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());
    }

    private static Property property(
        long id, String key, String value, Property.Scope scope, Long scopeId, int environment) {

        Property property = new Property();

        property.setId(id);
        property.setKey(key);
        property.setScope(scope);
        property.setScopeId(scopeId);
        property.setEnvironment(environment);
        property.setEnabled(true);
        property.setValue(Map.of("value", value));

        return property;
    }
}
