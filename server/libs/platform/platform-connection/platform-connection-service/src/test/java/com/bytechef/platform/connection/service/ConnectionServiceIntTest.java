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

package com.bytechef.platform.connection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.config.ConnectionIntTestConfiguration;
import com.bytechef.platform.connection.config.ConnectionIntTestConfigurationSharedMocks;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.platform.credential.store.exception.ReadOnlyCredentialStoreException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.relational.core.mapping.event.AbstractRelationalEventListener;
import org.springframework.data.relational.core.mapping.event.AfterSaveEvent;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
@SpringBootTest(classes = ConnectionIntTestConfiguration.class)
@Import({
    PostgreSQLContainerConfiguration.class, ConnectionServiceIntTest.AfterSaveListenerConfiguration.class
})
@ConnectionIntTestConfigurationSharedMocks
class ConnectionServiceIntTest {

    @Autowired
    private AfterSaveRecordingListener afterSaveRecordingListener;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private TestExternalConnectionCredentialStore testExternalConnectionCredentialStore;

    @AfterEach
    void afterEach() {
        connectionRepository.deleteAll();
        tagRepository.deleteAll();

        afterSaveRecordingListener.clear();
        testExternalConnectionCredentialStore.clear();
        testExternalConnectionCredentialStore.setReadOnly(false);
    }

    @Test
    void testCreate() {
        Connection connection = getConnection();

        Tag tag = tagRepository.save(new Tag("tag1"));

        connection.setTags(List.of(tag));

        connection = connectionService.create(connection);

        assertThat(connection)
            .hasFieldOrPropertyWithValue("name", "name")
            .hasFieldOrPropertyWithValue("tagIds", List.of(Validate.notNull(tag.getId(), "id")));
    }

    @Test
    void testCreateWithParameters() {
        AuthorizationType authorizationType = AuthorizationType.BASIC_AUTH;
        String componentName = "componentName";
        int connectionVersion = 1;
        Environment environment = Environment.PRODUCTION;
        String name = "name";
        Map<String, Object> parameters = Map.of("key1", "value1");
        PlatformType type = PlatformType.AUTOMATION;

        Connection connection = connectionService.create(
            authorizationType, componentName, connectionVersion, environment.ordinal(), name, parameters, type);

        assertThat(connection)
            .hasFieldOrPropertyWithValue("authorizationType", authorizationType)
            .hasFieldOrPropertyWithValue("componentName", componentName)
            .hasFieldOrPropertyWithValue("connectionVersion", connectionVersion)
            .hasFieldOrPropertyWithValue("environment", environment.ordinal())
            .hasFieldOrPropertyWithValue("name", name)
            .hasFieldOrPropertyWithValue("parameters", parameters)
            .hasFieldOrPropertyWithValue("type", type);
    }

    @Test
    void testCreateWithAuthorizationTypNone() {
        String componentName = "componentName";
        int connectionVersion = 1;
        Environment environment = Environment.PRODUCTION;
        String name = "name";
        Map<String, Object> parameters = Map.of("key1", "value1");
        PlatformType type = PlatformType.AUTOMATION;

        Connection connection = connectionService.create(
            null, componentName, connectionVersion, environment.ordinal(), name, parameters, type);

        assertThat(connection)
            .hasFieldOrPropertyWithValue("authorizationType", connection.getAuthorizationType())
            .hasFieldOrPropertyWithValue("componentName", componentName)
            .hasFieldOrPropertyWithValue("connectionVersion", connectionVersion)
            .hasFieldOrPropertyWithValue("environment", environment.ordinal())
            .hasFieldOrPropertyWithValue("name", name)
            .hasFieldOrPropertyWithValue("parameters", parameters)
            .hasFieldOrPropertyWithValue("type", type);
    }

    @Test
    void testDelete() {
        Connection connection = connectionRepository.save(getConnection());

        connectionService.delete(Validate.notNull(connection.getId(), "id"));

        assertThat(connectionRepository.findById(connection.getId())).isNotPresent();
    }

    @Test
    void testGetConnection() {
        Connection connection = getConnection();

        Tag tag = new Tag("tag1");

        tag = tagRepository.save(tag);

        connection.setTags(List.of(tag));

        connection = connectionRepository.save(connection);

        assertThat(connectionService.getConnection(Validate.notNull(connection.getId(), "id"))).isEqualTo(connection);
        assertThat(connectionService.getConnections(null, null, tag.getId(), null, PlatformType.AUTOMATION)).hasSize(1);
    }

    @Test
    void testUpdateConnectionCredentialStatusMarksCredentialsStatusUpdatedForAfterSaveListeners() {
        Connection connection = connectionRepository.save(getConnection());

        afterSaveRecordingListener.clear();

        connectionService.updateConnectionCredentialStatus(
            Validate.notNull(connection.getId(), "id"), Connection.CredentialStatus.INVALID);

        assertThat(afterSaveRecordingListener.getCredentialsStatusUpdatedFlags()).containsExactly(true);
    }

    @Test
    void getGetConnections() {
        connectionRepository.save(getConnection());

        assertThat(connectionService.getConnections(null, null, null, null, PlatformType.AUTOMATION)).hasSize(1);
    }

    @Test
    void testCreateExternalBackedConnection() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        Connection saved = connectionService.create(connection);

        Long id = Validate.notNull(saved.getId(), "id");

        assertThat(saved.getCredentialStoreType())
            .isEqualTo(CredentialStoreType.HASHICORP_VAULT);
        assertThat(saved.getCredentialRef()).isNotBlank();
        assertThat((Map<String, Object>) saved.getParameters()).containsEntry("key1", "value1");

        Connection persistedRow = Validate.notNull(
            connectionRepository.findById(id)
                .orElse(null),
            "persisted row");

        assertThat(persistedRow.getParameters()).isEmpty();
        assertThat(persistedRow.getCredentialRef()).isNotBlank();

        Connection viaService = connectionService.getConnection(id);

        assertThat((Map<String, Object>) viaService.getParameters()).containsEntry("key1", "value1");
    }

    @Test
    void testUpdateParametersOnExternalStore() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        Connection saved = connectionService.create(connection);
        Long id = Validate.notNull(saved.getId(), "id");

        Connection updated = connectionService.updateConnectionParameters(
            id, Map.of("key2", "value2"));

        assertThat((Map<String, Object>) updated.getParameters())
            .containsEntry("key1", "value1")
            .containsEntry("key2", "value2");
    }

    @Test
    void testUpdateTagsOnExternalStoreKeepsInlineParametersEmpty() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        Connection saved = connectionService.create(connection);
        Long id = Validate.notNull(saved.getId(), "id");

        connectionService.update(id, List.of());

        Connection persistedRow = Validate.notNull(
            connectionRepository.findById(id)
                .orElse(null),
            "persisted row");

        assertThat(persistedRow.getParameters()).isEmpty();
        assertThat(persistedRow.getCredentialStoreType()).isEqualTo(CredentialStoreType.HASHICORP_VAULT);
    }

    @Test
    void testDeleteExternalBackedConnection() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        Connection saved = connectionService.create(connection);
        Long id = Validate.notNull(saved.getId(), "id");

        connectionService.delete(id);

        assertThat(connectionRepository.findById(id)).isNotPresent();
        assertThat(testExternalConnectionCredentialStore.hasSecret(saved)).isFalse();
    }

    @Test
    void testCreateRefusedWhenStoreReadOnly() {
        testExternalConnectionCredentialStore.setReadOnly(true);

        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        assertThatThrownBy(() -> connectionService.create(connection))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);
    }

    @Test
    void testRegisterExistingForReadOnlyStore() {
        Connection seed = new Connection();
        seed.setCredentialRef("preprovisioned-ref-123");

        testExternalConnectionCredentialStore.storeSecret(seed, Map.of("apiKey", "secret-from-vault"));

        testExternalConnectionCredentialStore.setReadOnly(true);

        Connection connection = new Connection();

        connection.setComponentName("componentName");
        connection.setName("registered");
        connection.setType(PlatformType.AUTOMATION);

        Connection registered = connectionService.registerExisting(
            connection, CredentialStoreType.HASHICORP_VAULT, "preprovisioned-ref-123");

        Connection viaService = connectionService.getConnection(Validate.notNull(registered.getId(), "id"));

        assertThat((Map<String, Object>) viaService.getParameters()).containsEntry("apiKey", "secret-from-vault");
        assertThat(viaService.getCredentialRef()).isEqualTo("preprovisioned-ref-123");
    }

    @Test
    void testExternalSecretIsAvailableToAfterSaveListeners() {
        Connection created = createExternalConnection();

        connectionService.updateConnectionCredentialStatus(
            Validate.notNull(created.getId(), "id"), Connection.CredentialStatus.VALID);

        List<Map<String, ?>> externalSecrets = afterSaveRecordingListener.getExternalSecrets();

        assertThat(externalSecrets)
            .hasSize(2)
            .allSatisfy(
                externalSecret -> assertThat(externalSecret).isEqualTo(Map.of("key1", "value1")));
    }

    @Test
    void testUpdateWithParametersOnExternalStoreWritesToStore() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        Connection updated = connectionService.update(
            id, "renamed", List.of(), Map.of("key1", "new-value"), created.getVersion());

        assertThat(updated.getParameters()).isEqualTo(Map.of("key1", "new-value"));
        assertExternalConnection(id, "renamed", Map.of("key1", "new-value"));
    }

    @Test
    void testReplaceParametersWithVersionOnExternalStoreWritesToStore() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        Connection updated = connectionService.replaceConnectionParameters(
            id, Map.of("key2", "new-value"), created.getVersion());

        assertThat(updated.getParameters()).isEqualTo(Map.of("key2", "new-value"));
        assertExternalConnection(id, "name", Map.of("key2", "new-value"));
    }

    @Test
    void testStaleUpdatesOnExternalStoreKeepSecret() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");
        int staleVersion = created.getVersion();

        connectionService.update(id, "concurrent", List.of(), staleVersion);

        assertThatThrownBy(
            () -> connectionService.update(id, "renamed", List.of(), Map.of("key1", "stale"), staleVersion))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThatThrownBy(
            () -> connectionService.replaceConnectionParameters(id, Map.of("key1", "stale"), staleVersion))
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertExternalConnection(id, "concurrent", Map.of("key1", "value1"));
    }

    @Test
    void testChangedParametersRefusedWhenStoreReadOnly() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");
        int version = created.getVersion();

        testExternalConnectionCredentialStore.setReadOnly(true);

        assertThatThrownBy(
            () -> connectionService.update(id, "renamed", List.of(), Map.of("key1", "new-value"), version))
                .isInstanceOf(ReadOnlyCredentialStoreException.class);
        assertThatThrownBy(
            () -> connectionService.replaceConnectionParameters(id, Map.of("key1", "new-value"), version))
                .isInstanceOf(ReadOnlyCredentialStoreException.class);

        assertExternalConnection(id, "name", Map.of("key1", "value1"));
    }

    @Test
    void testRenameWithUnchangedParametersAllowedWhenStoreReadOnly() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        testExternalConnectionCredentialStore.setReadOnly(true);

        connectionService.update(id, "renamed", List.of(), Map.of("key1", "value1"), created.getVersion());

        assertExternalConnection(id, "renamed", Map.of("key1", "value1"));
    }

    @Test
    void testRegisterExistingRejectsARefWithNoSecret() {
        Connection connection = getRegisteredConnection();

        assertThatThrownBy(
            () -> connectionService.registerExisting(connection, CredentialStoreType.HASHICORP_VAULT, "missing-ref"))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("missing-ref");

        assertThat(connectionRepository.count()).isZero();
    }

    @Test
    void testRegisterExistingRejectsATooLongRef() {
        Connection connection = getRegisteredConnection();
        String credentialRef = "a".repeat(256);

        assertThatThrownBy(
            () -> connectionService.registerExisting(connection, CredentialStoreType.HASHICORP_VAULT, credentialRef))
                .isInstanceOf(ConfigurationException.class);

        assertThat(connectionRepository.count()).isZero();
    }

    @Test
    void testDeleteRegisteredConnectionKeepsTheSecret() {
        Connection seed = seedSecret("preprovisioned-ref", Map.of("apiKey", "secret-from-vault"));

        Connection registered = connectionService.registerExisting(
            getRegisteredConnection(), CredentialStoreType.HASHICORP_VAULT, "preprovisioned-ref");

        long id = Validate.notNull(registered.getId(), "id");

        connectionService.delete(id);

        assertThat(connectionRepository.findById(id)).isNotPresent();
        assertThat(testExternalConnectionCredentialStore.getSecret(seed))
            .isEqualTo(Map.of("apiKey", "secret-from-vault"));
    }

    @Test
    void testDeleteKeepsTheSecretWhenTheTransactionRollsBack() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            connectionService.delete(id);

            transactionStatus.setRollbackOnly();
        });

        assertThat(connectionRepository.findById(id)).isPresent();
        assertThat(testExternalConnectionCredentialStore.getSecret(created)).isEqualTo(Map.of("key1", "value1"));
    }

    @Test
    void testCreateDeletesTheSecretWhenTheInsertFails() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);
        connection.setName("n".repeat(300));

        assertThatThrownBy(() -> connectionService.create(connection)).isInstanceOf(DataAccessException.class);

        assertThat(testExternalConnectionCredentialStore.getSecretCount()).isZero();
    }

    @Test
    void testListingReturnsAConnectionWhoseSecretCannotBeRead() {
        Connection readableConnection = createExternalConnection();
        Connection unreadableConnection = createExternalConnection();

        testExternalConnectionCredentialStore.failOnRead(
            Validate.notNull(unreadableConnection.getCredentialRef(), "credentialRef"));

        List<Connection> connections = connectionService.getConnections(PlatformType.AUTOMATION);

        Map<Long, Map<String, ?>> parametersById = new HashMap<>();

        for (Connection connection : connections) {
            parametersById.put(connection.getId(), connection.getParameters());
        }

        assertThat(parametersById)
            .containsOnlyKeys(readableConnection.getId(), unreadableConnection.getId())
            .containsEntry(readableConnection.getId(), Map.of("key1", "value1"));
        assertThat(parametersById.get(unreadableConnection.getId())).isEmpty();
    }

    @Test
    void testGetConnectionsByIdReturnsAConnectionWhoseSecretCannotBeRead() {
        Connection readableConnection = createExternalConnection();
        Connection unreadableConnection = createUnreadableConnection();

        List<Connection> connections = connectionService.getConnections(
            List.of(
                Validate.notNull(readableConnection.getId(), "id"),
                Validate.notNull(unreadableConnection.getId(), "id")));

        assertThat(connections).extracting(Connection::getId)
            .containsExactlyInAnyOrder(readableConnection.getId(), unreadableConnection.getId());
    }

    @Test
    void testGetConnectionFailsWhenTheSecretIsMissing() {
        long id = Validate.notNull(createConnectionWithMissingSecret().getId(), "id");

        assertThatThrownBy(() -> connectionService.getConnection(id))
            .isInstanceOf(CredentialNotFoundException.class);
    }

    @Test
    void testMissingSecretDoesNotRollBackTheTransactionOfTheCaller() {
        long id = Validate.notNull(createConnectionWithMissingSecret().getId(), "id");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            assertThatThrownBy(() -> connectionService.getConnection(id))
                .isInstanceOf(CredentialNotFoundException.class);

            connectionService.updateCreatedBy(id, "other@localhost.com");
        });

        assertThat(connectionRepository.findById(id)).get()
            .extracting(Connection::getCreatedBy)
            .isEqualTo("other@localhost.com");
    }

    @Test
    void testReplaceConnectionParametersRestoresAMissingSecret() {
        Connection connection = createConnectionWithMissingSecret();

        long id = Validate.notNull(connection.getId(), "id");

        connectionService.replaceConnectionParameters(id, Map.of("key1", "restored"), connection.getVersion());

        assertExternalConnection(id, "name", Map.of("key1", "restored"));
    }

    @Test
    void testMetadataUpdatesDoNotReadTheSecret() {
        Connection connection = createUnreadableConnection();
        Tag tag = tagRepository.save(new Tag("tag1"));

        long id = Validate.notNull(connection.getId(), "id");
        long tagId = Validate.notNull(tag.getId(), "id");

        connectionService.update(id, List.of(tagId));
        connectionService.updateConnectionCredentialStatus(id, Connection.CredentialStatus.INVALID);

        Connection persistedConnection = connectionRepository.findById(id)
            .orElseThrow();

        connectionService.update(id, "renamed", null, persistedConnection.getVersion());

        persistedConnection = connectionRepository.findById(id)
            .orElseThrow();

        assertThat(persistedConnection.getName()).isEqualTo("renamed");
        assertThat(persistedConnection.getTagIds()).containsExactly(tagId);
        assertThat(persistedConnection.getCredentialStatus()).isEqualTo(Connection.CredentialStatus.INVALID);
        assertThat(persistedConnection.getParameters()).isEmpty();
    }

    @Test
    void testDeleteWorksWhenTheStoreIsNoLongerRegistered() {
        Connection connection = getConnection();

        connection.setCredentialRef("orphaned-ref");
        connection.setCredentialStoreType(CredentialStoreType.AWS_SECRETS_MANAGER);
        connection.setParameters(Map.of());

        Connection savedConnection = connectionRepository.save(connection);

        long id = Validate.notNull(savedConnection.getId(), "id");

        connectionService.delete(id);

        assertThat(connectionRepository.findById(id)).isEmpty();
    }

    @Test
    void testReloadConnectionReadsARotatedSecret() {
        Connection connection = createExternalConnection();

        long id = Validate.notNull(connection.getId(), "id");

        testExternalConnectionCredentialStore.setReadOnly(true);

        assertThat(connectionService.getConnection(id)
            .getParameters()).isEqualTo(Map.of("key1", "value1"));

        testExternalConnectionCredentialStore.storeSecret(connection, Map.of("key1", "rotated"));

        assertThat(connectionService.getConnection(id)
            .getParameters()).isEqualTo(Map.of("key1", "value1"));
        assertThat(connectionService.reloadConnection(id)
            .getParameters()).isEqualTo(Map.of("key1", "rotated"));
    }

    @Test
    void testSecretsAreSeparatedByEnvironment() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);
        connection.setEnvironmentId(Environment.PRODUCTION.ordinal());

        Connection created = connectionService.create(connection);

        Connection otherEnvironmentProbe = new Connection();

        otherEnvironmentProbe.setCredentialRef(created.getCredentialRef());
        otherEnvironmentProbe.setEnvironmentId(Environment.STAGING.ordinal());

        assertThat(testExternalConnectionCredentialStore.hasSecret(otherEnvironmentProbe)).isFalse();
    }

    @Test
    void testUpdateConnectionParametersWritesTheSecretAfterTheVersionedSave() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        connectionService.updateConnectionParameters(id, Map.of("key2", "value2"));

        assertSecretWrittenAtPersistedVersion(id);
        assertThat(connectionService.getConnection(id)
            .getParameters()).isEqualTo(Map.of("key1", "value1", "key2", "value2"));
    }

    @Test
    void testReplaceConnectionParametersWritesTheSecretAfterTheVersionedSave() {
        Connection created = createExternalConnection();

        long id = Validate.notNull(created.getId(), "id");

        connectionService.replaceConnectionParameters(id, Map.of("key2", "value2"));

        assertSecretWrittenAtPersistedVersion(id);
        assertThat(connectionService.getConnection(id)
            .getParameters()).isEqualTo(Map.of("key2", "value2"));
    }

    private void assertSecretWrittenAtPersistedVersion(long id) {
        Connection persistedConnection = connectionRepository.findById(id)
            .orElseThrow();

        assertThat(testExternalConnectionCredentialStore.getLastVersionAtWrite())
            .isEqualTo(persistedConnection.getVersion());
        assertThat(persistedConnection.getParameters()).isEmpty();
    }

    private Connection seedSecret(String credentialRef, Map<String, ?> payload) {
        Connection seed = new Connection();

        seed.setCredentialRef(credentialRef);

        testExternalConnectionCredentialStore.storeSecret(seed, payload);

        return seed;
    }

    private static Connection getRegisteredConnection() {
        Connection connection = new Connection();

        connection.setComponentName("componentName");
        connection.setName("registered");
        connection.setType(PlatformType.AUTOMATION);

        return connection;
    }

    private void assertExternalConnection(long id, String name, Map<String, ?> parameters) {
        Connection persistedConnection = Validate.notNull(
            connectionRepository.findById(id)
                .orElse(null),
            "persistedConnection");

        assertThat(persistedConnection.getName()).isEqualTo(name);
        assertThat(persistedConnection.getParameters()).isEmpty();
        assertThat(testExternalConnectionCredentialStore.getSecret(persistedConnection)).isEqualTo(parameters);

        Connection connection = connectionService.getConnection(id);

        assertThat(connection.getParameters()).isEqualTo(parameters);
    }

    private Connection createConnectionWithMissingSecret() {
        Connection connection = createExternalConnection();

        testExternalConnectionCredentialStore.deleteSecret(connection);

        return connection;
    }

    private Connection createUnreadableConnection() {
        Connection connection = createExternalConnection();

        testExternalConnectionCredentialStore.failOnRead(
            Validate.notNull(connection.getCredentialRef(), "credentialRef"));

        return connection;
    }

    private Connection createExternalConnection() {
        Connection connection = getConnection();

        connection.setCredentialStoreType(CredentialStoreType.HASHICORP_VAULT);

        return connectionService.create(connection);
    }

    private static Connection getConnection() {
        return Connection.builder()
            .authorizationType(AuthorizationType.BASIC_AUTH)
            .componentName("componentName")
            .name("name")
            .parameters(Map.of("key1", "value1"))
            .type(PlatformType.AUTOMATION)
            .build();
    }

    @TestConfiguration
    static class AfterSaveListenerConfiguration {

        @Bean
        AfterSaveRecordingListener afterSaveRecordingListener(
            TestExternalConnectionCredentialStore testExternalConnectionCredentialStore) {

            return new AfterSaveRecordingListener(testExternalConnectionCredentialStore);
        }
    }

    static class AfterSaveRecordingListener extends AbstractRelationalEventListener<Connection> {

        private final List<Boolean> credentialsStatusUpdatedFlags = Collections.synchronizedList(new ArrayList<>());
        private final List<Map<String, ?>> externalSecrets = Collections.synchronizedList(new ArrayList<>());
        private final TestExternalConnectionCredentialStore testExternalConnectionCredentialStore;

        AfterSaveRecordingListener(TestExternalConnectionCredentialStore testExternalConnectionCredentialStore) {
            this.testExternalConnectionCredentialStore = testExternalConnectionCredentialStore;
        }

        @Override
        protected void onAfterSave(AfterSaveEvent<Connection> afterSaveEvent) {
            Connection connection = afterSaveEvent.getEntity();

            credentialsStatusUpdatedFlags.add(connection.isCredentialsStatusUpdated());
            externalSecrets.add(testExternalConnectionCredentialStore.getStoredSecret(connection));
        }

        void clear() {
            credentialsStatusUpdatedFlags.clear();
            externalSecrets.clear();
        }

        List<Boolean> getCredentialsStatusUpdatedFlags() {
            return List.copyOf(credentialsStatusUpdatedFlags);
        }

        List<Map<String, ?>> getExternalSecrets() {
            return List.copyOf(externalSecrets);
        }
    }
}
