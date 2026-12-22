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

import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.credential.store.CredentialSecretCleanup;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.ReadOnlyCredentialStoreException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Service
public class PropertyServiceImpl implements PropertyService {

    private static final int MAX_UPDATE_ATTEMPTS = 20;

    private static final Logger log = LoggerFactory.getLogger(PropertyServiceImpl.class);

    private final List<CredentialStore> credentialStores;
    private final TransactionTemplate nestedTransactionTemplate;
    private final PropertyRepository propertyRepository;

    @SuppressFBWarnings("EI2")
    public PropertyServiceImpl(
        List<CredentialStore> credentialStores, PlatformTransactionManager platformTransactionManager,
        PropertyRepository propertyRepository) {

        this.credentialStores = credentialStores;
        this.nestedTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.propertyRepository = propertyRepository;

        this.nestedTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
    }

    @Override
    @Transactional
    public Property createPropertyIfAbsent(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {

        return fetchProperty(key, scope, scopeId)
            .or(() -> insertProperty(
                createProperty(key, scope, scopeId, null), property -> storeNewValue(property, value))
                    .map(this::populateValue))
            .orElseGet(() -> getProperty(key, scope, scopeId));
    }

    @Override
    @Transactional
    public void delete(String key, Property.Scope scope, Long scopeId) {
        delete(key, scope, scopeId, null);
    }

    @Override
    @Transactional
    public void delete(String key, Property.Scope scope, Long scopeId, @Nullable Long environmentId) {
        findProperty(key, scope, scopeId, environmentId)
            .ifPresent(property -> {
                propertyRepository.delete(property);

                CredentialSecretCleanup.deleteAfterCommit(getStore(property.getCredentialStoreType()), property);
            });
    }

    @Override
    public Optional<Property> fetchProperty(String key, Property.Scope scope, @Nullable Long scopeId) {
        return fetchProperty(key, scope, scopeId, null);
    }

    @Override
    public Optional<Property> fetchProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        return findProperty(key, scope, scopeId, environmentId).map(this::populateValue);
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
            return populateAll(propertyRepository.findAllByKeyInAndScope(keys, scope.ordinal()));
        } else if (scopeId == null) {
            return populateAll(
                propertyRepository.findAllByKeyInAndScopeAndEnvironment(keys, scope.ordinal(),
                    environmentId.intValue()));
        } else if (environmentId == null) {
            return populateAll(propertyRepository.findAllByKeyInAndScopeAndScopeId(keys, scope.ordinal(), scopeId));
        } else {
            return populateAll(
                propertyRepository.findAllByKeyInAndScopeAndScopeIdAndEnvironment(
                    keys, scope.ordinal(), scopeId, environmentId.intValue()));
        }
    }

    @Override
    @Transactional
    public void save(String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {
        save(key, value, scope, scopeId, null);
    }

    @Override
    @Transactional
    public void save(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        saveValue(key, property -> value, scope, scopeId, environmentId);
    }

    @Override
    @Transactional
    public void update(String key, boolean enabled, Property.Scope scope, @Nullable Long scopeId) {
        update(key, enabled, scope, scopeId, null);
    }

    @Override
    @Transactional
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

    private void deleteSecret(Property property) {
        CredentialStore store = getStore(property.getCredentialStoreType());

        if (!store.isReadOnly()) {
            store.deleteSecret(property);
        }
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

    private Optional<Property> findProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        if (scopeId == null && environmentId == null) {
            return propertyRepository.findByKeyAndScope(key, scope.ordinal());
        } else if (scopeId == null) {
            return propertyRepository.findByKeyAndScopeAndEnvironment(
                key, scope.ordinal(), environmentId.intValue());
        } else if (environmentId == null) {
            return propertyRepository.findByKeyAndScopeAndScopeId(key, scope.ordinal(), scopeId);
        } else {
            return propertyRepository.findByKeyAndScopeAndScopeIdAndEnvironment(
                key, scope.ordinal(), scopeId, environmentId.intValue());
        }
    }

    private CredentialStore resolveTargetStore() {
        return credentialStores.stream()
            .filter(store -> store.getType() != CredentialStoreType.DATABASE && !store.isReadOnly())
            .findFirst()
            .orElseGet(() -> getStore(CredentialStoreType.DATABASE));
    }

    private CredentialStore getStore(CredentialStoreType type) {
        return credentialStores.stream()
            .filter(store -> store.getType() == type)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                ("No CredentialStore registered for type %s. Configure bytechef.credential-store.external.provider" +
                    " or migrate this row to DATABASE.").formatted(type)));
    }

    private List<Property> populateAll(List<Property> properties) {
        properties.forEach(this::populateValueForListing);

        return properties;
    }

    private void populateValueForListing(Property property) {
        try {
            populateValue(property);
        } catch (RuntimeException runtimeException) {
            log.error(
                "Failed to read the value of property key={}, credentialStoreType={}", property.getKey(),
                property.getCredentialStoreType(), runtimeException);

            property.setValue(Map.of());
        }
    }

    private Property populateValue(Property property) {
        property.setValue(getStoredValue(property));

        return property;
    }

    private void storeNewValue(Property property, Map<String, ?> value) {
        if (MapUtils.isEmpty(value)) {
            return;
        }

        CredentialStore target = resolveTargetStore();

        property.setCredentialStoreType(target.getType());
        property.setCredentialRef(null);

        target.storeSecret(property, value);

        CredentialSecretCleanup.deleteOnRollback(target, property);
    }

    private void updateValue(Property property, Map<String, ?> value) {
        if (MapUtils.isEmpty(value)) {
            propertyRepository.save(property);

            return;
        }

        CredentialStore currentStore = getStore(property.getCredentialStoreType());

        if (currentStore.isReadOnly()) {
            throw new ReadOnlyCredentialStoreException(currentStore.getType());
        }

        CredentialStore target = resolveTargetStore();
        CredentialStoreType targetType = target.getType();

        if (targetType == CredentialStoreType.DATABASE && property.getCredentialStoreType() == targetType) {
            target.storeSecret(property, value);

            propertyRepository.save(property);

            return;
        }

        if (property.getCredentialStoreType() == targetType && property.getCredentialRef() != null) {
            propertyRepository.save(property);

            target.storeSecret(property, value);

            return;
        }

        CredentialSecretCleanup.deleteAfterCommit(getStore(property.getCredentialStoreType()), property);

        storeNewValue(property, value);

        propertyRepository.save(property);
    }

    private Optional<Property> insertProperty(Property property, Consumer<Property> propertyConsumer) {
        propertyConsumer.accept(property);

        try {
            Property savedProperty = nestedTransactionTemplate.execute(status -> propertyRepository.save(property));

            return Optional.of(savedProperty);
        } catch (DuplicateKeyException duplicateKeyException) {
            deleteSecret(property);

            return Optional.empty();
        }
    }

    private void saveUpdatedValue(
        String key, UnaryOperator<Map<String, ?>> valueUpdater, Property.Scope scope, @Nullable Long scopeId) {

        nestedTransactionTemplate.executeWithoutResult(
            status -> saveValue(
                key, property -> valueUpdater.apply(getStoredValue(property)), scope, scopeId, null));
    }

    private Map<String, ?> getStoredValue(Property property) {
        CredentialStore store = getStore(property.getCredentialStoreType());

        return store.getSecret(property);
    }

    private void saveValue(
        String key, Function<Property, Map<String, ?>> valueFunction, Property.Scope scope, @Nullable Long scopeId,
        @Nullable Long environmentId) {

        Optional<Property> propertyOptional = findProperty(key, scope, scopeId, environmentId);

        if (propertyOptional.isEmpty()) {
            Property newProperty = createProperty(key, scope, scopeId, environmentId);

            Optional<Property> insertedPropertyOptional = insertProperty(
                newProperty, property -> storeNewValue(property, valueFunction.apply(property)));

            if (insertedPropertyOptional.isPresent()) {
                return;
            }
        }

        Property property = propertyOptional
            .or(() -> findProperty(key, scope, scopeId, environmentId))
            .orElseThrow(() -> new IllegalArgumentException("Property not found: " + key));

        updateValue(property, valueFunction.apply(property));
    }

    private void saveProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId,
        Consumer<Property> propertyConsumer) {

        Optional<Property> propertyOptional = findProperty(key, scope, scopeId, environmentId);

        if (propertyOptional.isEmpty()) {
            Property newProperty = createProperty(key, scope, scopeId, environmentId);

            Optional<Property> insertedPropertyOptional = insertProperty(newProperty, propertyConsumer);

            if (insertedPropertyOptional.isPresent()) {
                return;
            }
        }

        Property property = propertyOptional
            .or(() -> findProperty(key, scope, scopeId, environmentId))
            .orElseThrow(() -> new IllegalArgumentException("Property not found: " + key));

        propertyConsumer.accept(property);

        propertyRepository.save(property);
    }
}
