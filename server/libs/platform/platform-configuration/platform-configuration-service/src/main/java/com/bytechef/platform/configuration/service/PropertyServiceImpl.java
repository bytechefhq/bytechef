/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.configuration.service;

import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Service
public class PropertyServiceImpl implements PropertyService {

    private static final int MAX_UPDATE_ATTEMPTS = 20;

    private static final Logger log = LoggerFactory.getLogger(PropertyServiceImpl.class);

    private final TransactionTemplate nestedTransactionTemplate;
    private final PropertyRepository propertyRepository;

    public PropertyServiceImpl(
        PlatformTransactionManager platformTransactionManager, PropertyRepository propertyRepository) {

        this.nestedTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.propertyRepository = propertyRepository;

        this.nestedTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
    }

    @Override
    public Property createPropertyIfAbsent(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {

        return fetchProperty(key, scope, scopeId)
            .or(() -> insertProperty(createProperty(key, scope, scopeId, null), property -> property.setValue(value)))
            .orElseGet(() -> getProperty(key, scope, scopeId));
    }

    @Override
    public void delete(String key, Property.Scope scope, Long scopeId) {
        delete(key, scope, scopeId, null);
    }

    @Override
    public void delete(String key, Property.Scope scope, Long scopeId, @Nullable Long environmentId) {
        fetchProperty(key, scope, scopeId, environmentId)
            .ifPresent(propertyRepository::delete);
    }

    @Override
    public Optional<Property> fetchProperty(String key, Property.Scope scope, @Nullable Long scopeId) {
        return fetchProperty(key, scope, scopeId, null);
    }

    @Override
    public Optional<Property> fetchProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        if (scopeId == null && environmentId == null) {
            return propertyRepository.findByKeyAndScope(key, scope.ordinal());
        } else if (scopeId == null) {
            return propertyRepository.findByKeyAndScopeAndEnvironment(key, scope.ordinal(), environmentId.intValue());
        } else if (environmentId == null) {
            return propertyRepository.findByKeyAndScopeAndScopeId(key, scope.ordinal(), scopeId);
        } else {
            return propertyRepository.findByKeyAndScopeAndScopeIdAndEnvironment(
                key, scope.ordinal(), scopeId, environmentId.intValue());
        }
    }

    @Override
    public Property getProperty(String key, Property.Scope scope, @Nullable Long scopeId) {
        return fetchProperty(key, scope, scopeId)
            .orElseThrow(() -> new IllegalArgumentException("Property not found: " + key));
    }

    @Override
    public Property getProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        return fetchProperty(key, scope, scopeId, environmentId)
            .orElseThrow(() -> new IllegalArgumentException("Property not found: " + key));
    }

    @Override
    public List<Property> getProperties(List<String> keys, Property.Scope scope, @Nullable Long scopeId) {
        return getProperties(keys, scope, scopeId, null);
    }

    @Override
    public List<Property> getProperties(
        List<String> keys, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        if (scopeId == null && environmentId == null) {
            return propertyRepository.findAllByKeyInAndScope(keys, scope.ordinal());
        } else if (scopeId == null) {
            return propertyRepository.findAllByKeyInAndScopeAndEnvironment(
                keys, scope.ordinal(), environmentId.intValue());
        } else if (environmentId == null) {
            return propertyRepository.findAllByKeyInAndScopeAndScopeId(keys, scope.ordinal(), scopeId);
        } else {
            return propertyRepository.findAllByKeyInAndScopeAndScopeIdAndEnvironment(
                keys, scope.ordinal(), scopeId, environmentId.intValue());
        }
    }

    @Override
    public List<Property> getPropertiesByKeyPrefix(
        String keyPrefix, Property.Scope scope, @Nullable Long scopeId, Long environmentId) {

        if (scopeId == null) {
            return propertyRepository.findAllByKeyStartingWithAndScopeAndScopeIdIsNullAndEnvironment(
                keyPrefix, scope.ordinal(), environmentId.intValue());
        }

        return propertyRepository.findAllByKeyStartingWithAndScopeAndScopeIdAndEnvironment(
            keyPrefix, scope.ordinal(), scopeId, environmentId.intValue());
    }

    @Override
    public void save(String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {
        save(key, value, scope, scopeId, null);
    }

    @Override
    public void save(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        saveProperty(key, scope, scopeId, environmentId, property -> property.setValue(value));
    }

    @Override
    public Optional<Property> tryCreateProperty(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        Optional<Property> propertyOptional = fetchProperty(key, scope, scopeId, environmentId);

        if (propertyOptional.isPresent()) {
            return Optional.empty();
        }

        Property property = createProperty(key, scope, scopeId, environmentId);

        return insertProperty(property, newProperty -> newProperty.setValue(value));
    }

    @Override
    public void deleteProperty(Property property) {
        propertyRepository.delete(property);
    }

    @Override
    public Optional<Property> tryUpdateProperty(Property property, String key, Map<String, ?> value) {
        property.setKey(key);
        property.setValue(value);

        try {
            return Optional.ofNullable(nestedTransactionTemplate.execute(status -> propertyRepository.save(property)));
        } catch (DuplicateKeyException duplicateKeyException) {
            return Optional.empty();
        }
    }

    @Override
    public void update(String key, boolean enabled, Property.Scope scope, @Nullable Long scopeId) {
        update(key, enabled, scope, scopeId, null);
    }

    @Override
    public void update(
        String key, boolean enabled, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        saveProperty(key, scope, scopeId, environmentId, property -> property.setEnabled(enabled));
    }

    @Override
    public void updateValue(
        String key, UnaryOperator<Map<String, ?>> valueUpdater, Property.Scope scope, @Nullable Long scopeId) {

        for (int attempt = 1; attempt < MAX_UPDATE_ATTEMPTS; attempt++) {
            try {
                saveUpdatedValue(key, valueUpdater, scope, scopeId);

                return;
            } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
                log.debug("Property {} changed while it was being updated, retrying", key);
            }
        }

        saveUpdatedValue(key, valueUpdater, scope, scopeId);
    }

    private static Property createProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        Property property = new Property();

        property.setEnabled(true);

        if (environmentId != null) {
            property.setEnvironment(environmentId.intValue());
        }

        property.setKey(key);
        property.setScope(scope);
        property.setScopeId(scopeId);

        return property;
    }

    private Optional<Property> insertProperty(Property property, Consumer<Property> propertyConsumer) {
        propertyConsumer.accept(property);

        try {
            Property savedProperty = nestedTransactionTemplate.execute(status -> propertyRepository.save(property));

            return Optional.of(savedProperty);
        } catch (DuplicateKeyException duplicateKeyException) {
            return Optional.empty();
        }
    }

    private void saveUpdatedValue(
        String key, UnaryOperator<Map<String, ?>> valueUpdater, Property.Scope scope, @Nullable Long scopeId) {

        saveProperty(
            key, scope, scopeId, null, property -> property.setValue(valueUpdater.apply(property.getValue())));
    }

    private void saveProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId,
        Consumer<Property> propertyConsumer) {

        Optional<Property> propertyOptional = fetchProperty(key, scope, scopeId, environmentId);

        if (propertyOptional.isEmpty()) {
            Property newProperty = createProperty(key, scope, scopeId, environmentId);

            Optional<Property> insertedPropertyOptional = insertProperty(newProperty, propertyConsumer);

            if (insertedPropertyOptional.isPresent()) {
                return;
            }
        }

        Property property = propertyOptional.orElseGet(() -> getProperty(key, scope, scopeId, environmentId));

        propertyConsumer.accept(property);

        propertyRepository.save(property);
    }
}
