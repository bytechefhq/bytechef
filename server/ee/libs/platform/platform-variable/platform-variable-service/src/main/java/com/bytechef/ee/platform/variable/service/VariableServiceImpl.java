/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.service;

import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.exception.VariableErrorType;
import com.bytechef.ee.platform.variable.validator.VariableNameValidator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class VariableServiceImpl implements VariableService {

    private final PropertyService propertyService;

    @SuppressFBWarnings("EI")
    public VariableServiceImpl(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @Override
    public Variable create(VariableScope scope, long environmentId, String name, String value) {
        validateEnvironment(environmentId);
        VariableNameValidator.validate(name, value);

        String key = Variable.KEY_PREFIX + name;
        Property.Scope propertyScope = toPropertyScope(scope);

        return toVariable(createProperty(key, value, propertyScope, scope, environmentId, name));
    }

    @Override
    public void delete(VariableScope scope, long environmentId, long id) {
        validateEnvironment(environmentId);

        Property property = getProperty(scope, environmentId, id);

        try {
            propertyService.deleteProperty(property);
        } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
            throw new ConfigurationException(
                "Variable changed or was deleted concurrently: " + id, VariableErrorType.VARIABLE_NOT_FOUND);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getVariableMap(VariableScope scope, long environmentId) {
        Map<String, String> variableMap = new LinkedHashMap<>();

        for (Variable variable : getVariables(scope, environmentId)) {
            variableMap.put(variable.name(), variable.value());
        }

        return variableMap;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Variable> getVariables(VariableScope scope, long environmentId) {
        validateEnvironment(environmentId);

        List<Property> properties = propertyService.getPropertiesByKeyPrefix(
            Variable.KEY_PREFIX, toPropertyScope(scope), scope.workspaceId(), environmentId);

        return properties.stream()
            .map(VariableServiceImpl::toVariable)
            .sorted(Comparator.comparing(Variable::name, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    @Override
    public Variable update(VariableScope scope, long environmentId, long id, String name, String value) {
        validateEnvironment(environmentId);
        VariableNameValidator.validate(name, value);

        Property property = getProperty(scope, environmentId, id);

        Optional<Property> updatedPropertyOptional;

        try {
            updatedPropertyOptional = propertyService.tryUpdateProperty(
                property, Variable.KEY_PREFIX + name, Map.of(Variable.VALUE_KEY, value));
        } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
            throw new ConfigurationException(
                "Variable not found: " + id, optimisticLockingFailureException, VariableErrorType.VARIABLE_NOT_FOUND);
        }

        if (updatedPropertyOptional.isEmpty()) {
            throw nameAlreadyExists(name);
        }

        return toVariable(updatedPropertyOptional.get());
    }

    private Property createProperty(
        String key, String value, Property.Scope propertyScope, VariableScope scope, long environmentId,
        String name) {

        Optional<Property> createdPropertyOptional = propertyService.tryCreateProperty(
            key, Map.of(Variable.VALUE_KEY, value), propertyScope, scope.workspaceId(), environmentId);

        if (createdPropertyOptional.isEmpty()) {
            throw nameAlreadyExists(name);
        }

        return createdPropertyOptional.get();
    }

    private Property getProperty(VariableScope scope, long environmentId, long id) {
        List<Property> properties = propertyService.getPropertiesByKeyPrefix(
            Variable.KEY_PREFIX, toPropertyScope(scope), scope.workspaceId(), environmentId);

        return properties.stream()
            .filter(property -> Objects.equals(property.getId(), id))
            .findFirst()
            .orElseThrow(() -> new ConfigurationException(
                "Variable not found: " + id, VariableErrorType.VARIABLE_NOT_FOUND));
    }

    private static Property.Scope toPropertyScope(VariableScope scope) {
        return switch (scope.type()) {
            case WORKSPACE -> Property.Scope.WORKSPACE;
            case EMBEDDED -> Property.Scope.EMBEDDED;
        };
    }

    private static ConfigurationException nameAlreadyExists(String name) {
        return new ConfigurationException(
            "Variable '" + name + "' already exists", VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS);
    }

    private static void validateEnvironment(long environmentId) {
        if (environmentId < 0 || environmentId >= Environment.values().length) {
            throw new ConfigurationException(
                "Unknown environment: " + environmentId, VariableErrorType.VARIABLE_ENVIRONMENT_INVALID);
        }
    }

    private static Variable toVariable(Property property) {
        String key = property.getKey();
        Object value = property.get(Variable.VALUE_KEY);

        int environment = Objects.requireNonNull(property.getEnvironment(), "environment");

        return new Variable(
            Objects.requireNonNull(property.getId(), "id"), key.substring(Variable.KEY_PREFIX.length()),
            value == null ? "" : String.valueOf(value), environment, property.getCreatedBy(),
            property.getCreatedDate(), property.getLastModifiedBy(), property.getLastModifiedDate());
    }
}
