/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.hashicorp.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.platform.credential.store.exception.ReadOnlyCredentialStoreException;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.vault.core.VaultKeyValueOperations;
import org.springframework.vault.core.VaultKeyValueOperationsSupport;
import org.springframework.vault.core.VaultTemplate;
import org.springframework.vault.support.VaultResponse;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.vault.VaultContainer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = HashiCorpVaultCredentialStoreIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Testcontainers
class HashiCorpVaultCredentialStoreIntTest {

    private static final String VAULT_TOKEN = "test-root-token";

    @Container
    static VaultContainer<?> vault = new VaultContainer<>(DockerImageName.parse("hashicorp/vault:1.15"))
        .withVaultToken(VAULT_TOKEN);

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("bytechef.credential-store.cache.ttl", () -> "5m");
        registry.add("bytechef.credential-store.external.provider", () -> "hashicorp-vault");
        registry.add("bytechef.credential-store.hashicorp-vault.uri", vault::getHttpHostAddress);
        registry.add("bytechef.credential-store.hashicorp-vault.authentication", () -> "token");
        registry.add("bytechef.credential-store.hashicorp-vault.kv-mount", () -> "secret");
        registry.add("bytechef.credential-store.hashicorp-vault.token", () -> VAULT_TOKEN);
        registry.add("vault.uri", vault::getHttpHostAddress);
        registry.add("vault.authentication", () -> "token");
        registry.add("vault.token", () -> VAULT_TOKEN);
    }

    @Autowired
    private HashiCorpVaultCredentialStore store;

    @Autowired
    private VaultTemplate vaultTemplate;

    @Test
    void testGetTypeReportsHashicorpVault() {
        assertThat(store.getType()).isEqualTo(CredentialStoreType.HASHICORP_VAULT);
    }

    @Test
    void testIsReadOnlyDefaultsToFalse() {
        assertThat(store.isReadOnly()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testStoreThenGetParametersRoundTrip() {
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "secret-value", "extraField", "42"));

        assertThat(connection.getCredentialRef()).isNotBlank();
        assertThat(connection.getParameters()).isEmpty();

        Map<String, Object> retrieved = (Map<String, Object>) store.getSecret(connection);

        assertThat(retrieved)
            .containsEntry("apiKey", "secret-value")
            .containsEntry("extraField", "42");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testUpdateExistingSecret() {
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "v1"));
        store.storeSecret(connection, Map.of("apiKey", "v2"));

        Map<String, Object> retrieved = (Map<String, Object>) store.getSecret(connection);

        assertThat(retrieved).containsEntry("apiKey", "v2");
    }

    @Test
    void testDeleteParametersRemovesSecret() {
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "to-be-deleted"));

        String ref = connection.getCredentialRef();

        store.deleteSecret(connection);

        Connection probe = new Connection();

        probe.setCredentialRef(ref);

        assertSecretNotFound(store, probe);
    }

    @Test
    void testGetParametersWithNoCredentialRefReturnsEmpty() {
        Connection connection = new Connection();

        assertThat(store.getSecret(connection)).isEmpty();
    }

    @Test
    void testDefaultPathSeparatesTenants() {
        Connection connection = new Connection();

        TenantContext.runWithTenantId("000001", () -> store.storeSecret(connection, Map.of("apiKey", "tenant-one")));

        String ref = connection.getCredentialRef();

        assertThat(readSecret("bytechef/000001/development/" + ref)).contains("tenant-one");

        TenantContext.runWithTenantId("000002", () -> assertSecretNotFound(store, connection));
        TenantContext.runWithTenantId(
            "000001", () -> assertThat(store.getSecret(connection)).isEqualTo(Map.of("apiKey", "tenant-one")));
    }

    @Test
    void testRefCannotReachAnotherTenant() {
        Connection connection = new Connection();

        TenantContext.runWithTenantId("000001", () -> store.storeSecret(connection, Map.of("apiKey", "tenant-one")));

        Connection probe = new Connection();

        probe.setCredentialRef("../000001/" + connection.getCredentialRef());

        TenantContext.runWithTenantId(
            "000002", () -> assertThatThrownBy(() -> store.getSecret(probe))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("credentialRef"));
    }

    @Test
    void testEnvironmentPlaceholderUsesConnectionEnvironment() {
        HashiCorpVaultCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
        Connection connection = new Connection();

        connection.setEnvironmentId(Environment.PRODUCTION.ordinal());

        environmentStore.storeSecret(connection, Map.of("apiKey", "production-value"));

        assertThat(readSecret("bytechef/public/production/" + connection.getCredentialRef()))
            .contains("production-value");
        assertThat(environmentStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "production-value"));

        environmentStore.deleteSecret(connection);

        assertSecretNotFound(environmentStore, connection);
    }

    @Test
    void testEnvironmentPlaceholderUsesPropertyEnvironment() {
        HashiCorpVaultCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
        Property property = new Property();

        property.setEnvironment(Environment.STAGING.ordinal());

        environmentStore.storeSecret(property, Map.of("apiKey", "staging-value"));

        assertThat(readSecret("bytechef/public/staging/" + property.getCredentialRef())).contains("staging-value");
    }

    @Test
    void testEnvironmentPlaceholderUsesGlobalForPropertyWithoutEnvironment() {
        HashiCorpVaultCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
        Property property = new Property();

        environmentStore.storeSecret(property, Map.of("apiKey", "global-value"));

        assertThat(readSecret("bytechef/public/global/" + property.getCredentialRef())).contains("global-value");
    }

    @Test
    void testHasSecretIsFalseForUnknownRef() {
        Connection probe = new Connection();

        probe.setCredentialRef("unknown-ref");

        assertThat(store.hasSecret(probe)).isFalse();
    }

    @Test
    void testHasSecretIsTrueForAStoredSecret() {
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "present"));

        assertThat(store.hasSecret(connection)).isTrue();
    }

    @Test
    void testDeleteOfAMissingSecretIsIdempotent() {
        Connection probe = new Connection();

        probe.setCredentialRef("never-stored");

        store.deleteSecret(probe);
        store.deleteSecret(probe);

        assertSecretNotFound(store, probe);
    }

    @Test
    void testReadOnlyStoreDoesNotCacheAMiss() {
        HashiCorpVaultCredentialStore readOnlyStore = createReadOnlyStore();
        Connection connection = new Connection();

        connection.setCredentialRef("provisioned-later");

        assertSecretNotFound(readOnlyStore, connection);

        store.storeSecret(connection, Map.of("apiKey", "provisioned"));

        assertThat(readOnlyStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "provisioned"));
    }

    @Test
    void testReadOnlyStoreReadsAnEvictedSecretAgain() {
        HashiCorpVaultCredentialStore readOnlyStore = createReadOnlyStore();
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "v1"));

        assertThat(readOnlyStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "v1"));

        store.storeSecret(connection, Map.of("apiKey", "v2"));

        assertThat(readOnlyStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "v1"));

        readOnlyStore.evictSecret(connection);

        assertThat(readOnlyStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "v2"));
    }

    @Test
    void testReadOnlyStoreRefusesWrites() {
        HashiCorpVaultCredentialStore readOnlyStore = createReadOnlyStore();
        Connection connection = new Connection();

        assertThatThrownBy(() -> readOnlyStore.storeSecret(connection, Map.of("apiKey", "value")))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);
        assertThatThrownBy(() -> readOnlyStore.deleteSecret(connection))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);
    }

    private static void assertSecretNotFound(CredentialStore credentialStore, Connection connection) {
        assertThatThrownBy(() -> credentialStore.getSecret(connection))
            .isInstanceOf(CredentialNotFoundException.class)
            .hasMessageContaining(connection.getCredentialRef());
    }

    private HashiCorpVaultCredentialStore createReadOnlyStore() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.CredentialStore credentialStore = applicationProperties.getCredentialStore();

        ApplicationProperties.CredentialStore.Cache cache = credentialStore.getCache();

        cache.setTtl(Duration.ofMinutes(5));

        ApplicationProperties.CredentialStore.HashiCorpVault hashiCorpVault = credentialStore.getHashicorpVault();

        hashiCorpVault.setKvMount("secret");
        hashiCorpVault.setReadOnly(true);

        return new HashiCorpVaultCredentialStore(applicationProperties, vaultTemplate);
    }

    private HashiCorpVaultCredentialStore createStore(String pathTemplate) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.CredentialStore credentialStore = applicationProperties.getCredentialStore();

        credentialStore.setPathTemplate(pathTemplate);

        ApplicationProperties.CredentialStore.Cache cache = credentialStore.getCache();

        cache.setTtl(Duration.ofMinutes(5));

        ApplicationProperties.CredentialStore.HashiCorpVault hashiCorpVault = credentialStore.getHashicorpVault();

        hashiCorpVault.setKvMount("secret");

        return new HashiCorpVaultCredentialStore(applicationProperties, vaultTemplate);
    }

    private String readSecret(String path) {
        VaultKeyValueOperations vaultKeyValueOperations = vaultTemplate.opsForKeyValue(
            "secret", VaultKeyValueOperationsSupport.KeyValueBackend.KV_2);

        VaultResponse vaultResponse = vaultKeyValueOperations.get(path);

        return vaultResponse == null ? "" : String.valueOf(vaultResponse.getData());
    }
}
