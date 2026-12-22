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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.credential.store.CredentialSecret;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.platform.credential.store.exception.ReadOnlyCredentialStoreException;
import com.bytechef.platform.credential.store.service.DatabaseCredentialStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class PropertyServiceTest {

    private final CredentialStore databaseStore = stubStore(CredentialStoreType.DATABASE, false);
    private final PlatformTransactionManager platformTransactionManager = mock(
        PlatformTransactionManager.class);
    private final PropertyRepository propertyRepository = mock(PropertyRepository.class);

    @Test
    void testSaveRoutesToExternalStoreWhenRegistered() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, false);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty());
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.save("k", Map.of("apiKey", "v"), Property.Scope.PLATFORM, null);

        verify(externalStore).storeSecret(any(CredentialSecret.class), any());
    }

    @Test
    void testSaveFallsBackToDatabaseWhenNoExternal() {
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore), platformTransactionManager, propertyRepository);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty());
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.save("k", Map.of("apiKey", "v"), Property.Scope.PLATFORM, null);

        verify(databaseStore).storeSecret(any(CredentialSecret.class), any());
    }

    @Test
    void testSaveOnReadOnlyExternalStoreFallsBackToDatabase() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, true);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty());
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.save("k", Map.of("apiKey", "v"), Property.Scope.PLATFORM, null);

        verify(databaseStore).storeSecret(any(CredentialSecret.class), any());
        verify(externalStore, never()).storeSecret(any(CredentialSecret.class), any());
        assertThat(getSavedProperty().getCredentialStoreType()).isEqualTo(CredentialStoreType.DATABASE);
    }

    @Test
    void testSaveOfAPropertyHeldInAReadOnlyStoreIsRefused() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, true);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("provisioned");

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));

        Map<String, ?> value = Map.of("apiKey", "v");

        assertThatThrownBy(() -> propertyService.save("k", value, Property.Scope.PLATFORM, null))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);

        verify(databaseStore, never()).storeSecret(any(CredentialSecret.class), any());
        verify(propertyRepository, never()).save(any(Property.class));
        assertThat(storedProperty.getCredentialStoreType()).isEqualTo(CredentialStoreType.AWS_SECRETS_MANAGER);
    }

    @Test
    void testSaveMigratesDatabaseRowToExternalAndDeletesFromDatabase() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, false);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);

        Property existingProperty = new Property();

        existingProperty.setKey("k");
        existingProperty.setScope(Property.Scope.PLATFORM);
        existingProperty.setEnabled(true);
        existingProperty.setCredentialStoreType(CredentialStoreType.DATABASE);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(existingProperty));
        doReturn(Map.of("apiKey", "old")).when(databaseStore)
            .getSecret(any());
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.save("k", Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        verify(databaseStore).deleteSecret(any(CredentialSecret.class));
        verify(externalStore).storeSecret(any(CredentialSecret.class), any());
    }

    @Test
    void testUpdateEnabledFlagDoesNotWriteExternalSecretToInlineColumn() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, false);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);

        Property existingProperty = new Property();

        existingProperty.setKey("k");
        existingProperty.setScope(Property.Scope.PLATFORM);
        existingProperty.setEnabled(true);
        existingProperty.setCredentialStoreType(CredentialStoreType.AWS_SECRETS_MANAGER);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(existingProperty));
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.update("k", false, Property.Scope.PLATFORM, null);

        ArgumentCaptor<Property> captor = ArgumentCaptor.forClass(Property.class);

        verify(propertyRepository).save(captor.capture());

        Property saved = captor.getValue();

        verify(externalStore, never()).getSecret(any());
        assertThat(saved.getCredentialStoreType()).isEqualTo(CredentialStoreType.AWS_SECRETS_MANAGER);
        assertThat(saved.isEnabled()).isFalse();
    }

    @Test
    void testFetchPropertyDispatchesReadToRowsOwnStore() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, false);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);

        Property existingProperty = new Property();

        existingProperty.setKey("k");
        existingProperty.setScope(Property.Scope.PLATFORM);
        existingProperty.setEnabled(true);
        existingProperty.setCredentialStoreType(CredentialStoreType.AWS_SECRETS_MANAGER);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(existingProperty));
        doReturn(Map.of("k", "v")).when(externalStore)
            .getSecret(any());

        propertyService.fetchProperty("k", Property.Scope.PLATFORM, null);

        verify(externalStore).getSecret(any(CredentialSecret.class));
        verify(databaseStore, never()).getSecret(any());
    }

    @Test
    void testGetPropertiesReturnsAPropertyWhoseSecretCannotBeRead() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, false);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);
        Property unreadableProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);
        Property readableProperty = createProperty(CredentialStoreType.DATABASE);

        when(externalStore.getSecret(any()))
            .thenThrow(new CredentialNotFoundException(CredentialStoreType.AWS_SECRETS_MANAGER, "missing-ref"));
        when(propertyRepository.findAllByKeyInAndScope(List.of("k"), Property.Scope.PLATFORM.ordinal()))
            .thenReturn(List.of(unreadableProperty, readableProperty));

        List<Property> properties = propertyService.getProperties(List.of("k"), Property.Scope.PLATFORM, null);

        assertThat(properties).containsExactly(unreadableProperty, readableProperty);
        assertThat(unreadableProperty.getValue()).isEmpty();
    }

    @Test
    void testCreatePropertyIfAbsentReturnsTheValueStoredExternally() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty());
        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Property property = propertyService.createPropertyIfAbsent(
            "k", Map.of("apiKey", "v"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets.values()).containsExactly(Map.of("apiKey", "v"));
        assertThat(property.get("apiKey")).isEqualTo("v");
    }

    @Test
    void testLostCreateRaceDeletesTheSecretItStored() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("stored");
        externalStore.secrets.put("stored", Map.of("apiKey", "stored"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty(), Optional.of(storedProperty));
        when(propertyRepository.save(any(Property.class))).thenThrow(new DuplicateKeyException("k"));

        Property property = propertyService.createPropertyIfAbsent(
            "k", Map.of("apiKey", "v"), Property.Scope.PLATFORM, null);

        assertThat(property.get("apiKey")).isEqualTo("stored");
        assertThat(externalStore.secrets).containsOnlyKeys("stored");
    }

    @Test
    void testSaveThatLosesTheCreateRaceKeepsOneSecretWithTheNewValue() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("stored");
        externalStore.secrets.put("stored", Map.of("apiKey", "old"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.empty(), Optional.of(storedProperty));
        when(propertyRepository.save(any(Property.class)))
            .thenThrow(new DuplicateKeyException("k"))
            .thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.save("k", Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "new")));
    }

    @Test
    void testSaveToTheSameExternalStoreReplacesTheSecret() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("stored");
        externalStore.secrets.put("stored", Map.of("apiKey", "old"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));

        propertyService.save("k", Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "new")));
        assertThat(getSavedProperty().getValue()).isEmpty();
    }

    @Test
    void testSaveMovingToExternalStoreClearsTheDatabaseValue() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);
        Property storedProperty = createProperty(CredentialStoreType.DATABASE);

        storedProperty.setValue(Map.of("apiKey", "old"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));

        propertyService.save("k", Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets.values()).containsExactly(Map.of("apiKey", "new"));
        assertThat(getSavedProperty().getValue()).isEmpty();
    }

    @Test
    void testSaveEmptyValueKeepsTheExternalSecret() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("stored");
        externalStore.secrets.put("stored", Map.of("apiKey", "old"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));

        propertyService.save("k", Map.of(), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "old")));
        assertThat(getSavedProperty().getCredentialRef()).isEqualTo("stored");
    }

    @AfterEach
    void afterEach() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void testDeleteRemovesTheExternalSecretOnlyAfterCommit() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        stubStoredExternalProperty(externalStore);

        TransactionSynchronizationManager.initSynchronization();

        propertyService.delete("k", Property.Scope.PLATFORM, null);

        verify(propertyRepository).delete(any(Property.class));
        assertThat(externalStore.secrets).containsKey("stored");

        completeTransaction(true);

        assertThat(externalStore.secrets).isEmpty();
    }

    @Test
    void testDeleteThatRollsBackKeepsTheExternalSecret() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        stubStoredExternalProperty(externalStore);

        TransactionSynchronizationManager.initSynchronization();

        propertyService.delete("k", Property.Scope.PLATFORM, null);

        completeTransaction(false);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "old")));
    }

    @Test
    void testSaveRejectedByTheVersionCheckKeepsTheExternalSecret() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        stubStoredExternalProperty(externalStore);

        when(propertyRepository.save(any(Property.class)))
            .thenThrow(new OptimisticLockingFailureException("stale version"));

        Map<String, ?> newValue = Map.of("apiKey", "new");

        assertThatThrownBy(() -> propertyService.save("k", newValue, Property.Scope.PLATFORM, null))
            .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "old")));
    }

    @Test
    void testCreateThatRollsBackDeletesTheNewExternalSecret() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        when(propertyRepository.save(any(Property.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        TransactionSynchronizationManager.initSynchronization();

        propertyService.save("k", Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).hasSize(1);

        completeTransaction(false);

        assertThat(externalStore.secrets).isEmpty();
    }

    @Test
    void testUpdateValueChangesTheValueHeldInTheExternalStore() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        stubStoredExternalProperty(externalStore);

        propertyService.updateValue("k", value -> append(value, "-new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "old-new")));
        assertThat(getSavedProperty().getValue()).isEmpty();
    }

    @Test
    void testUpdateValueOfAMissingPropertyStoresTheValueExternally() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        when(propertyRepository.save(any(Property.class))).thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.updateValue("k", value -> Map.of("apiKey", "new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets.values()).containsExactly(Map.of("apiKey", "new"));
        assertThat(getSavedProperty().getValue()).isEmpty();
    }

    @Test
    void testUpdateValueOfAPropertyHeldInAReadOnlyStoreIsRefused() {
        CredentialStore externalStore = stubStore(CredentialStoreType.AWS_SECRETS_MANAGER, true);
        PropertyServiceImpl propertyService = new PropertyServiceImpl(
            List.of(databaseStore, externalStore), platformTransactionManager, propertyRepository);
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("provisioned");

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));

        assertThatThrownBy(
            () -> propertyService.updateValue(
                "k", value -> Map.of("apiKey", "new"), Property.Scope.PLATFORM, null))
                    .isInstanceOf(ReadOnlyCredentialStoreException.class);

        verify(propertyRepository, never()).save(any(Property.class));
    }

    @Test
    void testUpdateValueRetriedAfterAStaleSaveAppliesTheChangeOnce() {
        TestCredentialStore externalStore = new TestCredentialStore();
        PropertyServiceImpl propertyService = createPropertyService(externalStore);

        stubStoredExternalProperty(externalStore);

        when(propertyRepository.save(any(Property.class)))
            .thenThrow(new OptimisticLockingFailureException("stale version"))
            .thenAnswer(invocation -> invocation.getArgument(0));

        propertyService.updateValue("k", value -> append(value, "-new"), Property.Scope.PLATFORM, null);

        assertThat(externalStore.secrets).isEqualTo(Map.of("stored", Map.of("apiKey", "old-new")));
    }

    private static Map<String, ?> append(Map<String, ?> value, String suffix) {
        return Map.of("apiKey", value.get("apiKey") + suffix);
    }

    private void stubStoredExternalProperty(TestCredentialStore externalStore) {
        Property storedProperty = createProperty(CredentialStoreType.AWS_SECRETS_MANAGER);

        storedProperty.setCredentialRef("stored");
        externalStore.secrets.put("stored", Map.of("apiKey", "old"));

        when(propertyRepository.findByKeyAndScope("k", Property.Scope.PLATFORM.ordinal()))
            .thenReturn(Optional.of(storedProperty));
    }

    private static void completeTransaction(boolean committed) {
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();

        TransactionSynchronizationManager.clearSynchronization();

        for (TransactionSynchronization synchronization : synchronizations) {
            if (committed) {
                synchronization.afterCommit();
            }

            synchronization.afterCompletion(
                committed ? TransactionSynchronization.STATUS_COMMITTED
                    : TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    private PropertyServiceImpl createPropertyService(CredentialStore externalStore) {
        return new PropertyServiceImpl(
            List.of(new DatabaseCredentialStore(), externalStore), platformTransactionManager, propertyRepository);
    }

    private static Property createProperty(CredentialStoreType credentialStoreType) {
        Property property = new Property();

        property.setCredentialStoreType(credentialStoreType);
        property.setEnabled(true);
        property.setKey("k");
        property.setScope(Property.Scope.PLATFORM);

        return property;
    }

    private Property getSavedProperty() {
        ArgumentCaptor<Property> argumentCaptor = ArgumentCaptor.forClass(Property.class);

        verify(propertyRepository).save(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private static CredentialStore stubStore(CredentialStoreType type, boolean readOnly) {
        CredentialStore store = mock(CredentialStore.class);

        when(store.getType()).thenReturn(type);
        when(store.isReadOnly()).thenReturn(readOnly);
        doReturn(Map.of()).when(store)
            .getSecret(any());

        return store;
    }

    private static class TestCredentialStore implements CredentialStore {

        private final Map<String, Map<String, ?>> secrets = new HashMap<>();

        @Override
        public CredentialStoreType getType() {
            return CredentialStoreType.AWS_SECRETS_MANAGER;
        }

        @Override
        public boolean isReadOnly() {
            return false;
        }

        @Override
        public Map<String, ?> getSecret(CredentialSecret secret) {
            return secrets.getOrDefault(secret.getCredentialRef(), Map.of());
        }

        @Override
        public void storeSecret(CredentialSecret secret, Map<String, ?> payload) {
            if (secret.getCredentialRef() == null) {
                secret.setCredentialRef(String.valueOf(UUID.randomUUID()));
            }

            secrets.put(secret.getCredentialRef(), payload);

            secret.setPayload(Map.of());
        }

        @Override
        public void deleteSecret(CredentialSecret secret) {
            secrets.remove(secret.getCredentialRef());
        }
    }
}
