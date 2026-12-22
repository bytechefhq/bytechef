/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.aws.secretsmanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.SECRETSMANAGER;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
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
import java.util.UUID;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AwsSecretsManagerCredentialStoreIntTestConfiguration.class,
    properties = {
        "bytechef.credential-store.external.provider=aws-secrets-manager", "bytechef.edition=ee"
    })
@Testcontainers
class AwsSecretsManagerCredentialStoreIntTest {

    @Container
    private static final LocalStackContainer localStack = new LocalStackContainer(
        DockerImageName.parse("localstack/localstack:3.0"))
            .withServices(SECRETSMANAGER);

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("bytechef.credential-store.cache.ttl", () -> "5m");
        registry.add("spring.cloud.aws.region.static", localStack::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", localStack::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", localStack::getSecretKey);
        registry.add(
            "spring.cloud.aws.secretsmanager.endpoint",
            () -> localStack.getEndpointOverride(SECRETSMANAGER)
                .toString());
    }

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecretsManagerClient secretsManagerClient;

    @Autowired
    private AwsSecretsManagerCredentialStore store;

    @Test
    void testGetTypeReportsAwsSecretsManager() {
        assertThat(store.getType()).isEqualTo(CredentialStoreType.AWS_SECRETS_MANAGER);
    }

    @Test
    void testIsReadOnlyDefaultsToFalse() {
        assertThat(store.isReadOnly()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testStoreThenGetParametersRoundTrip() {
        Connection connection = new Connection();

        store.storeSecret(connection, Map.of("apiKey", "secret-value", "extraField", 42));

        assertThat(connection.getCredentialRef()).isNotBlank();
        assertThat(connection.getParameters()).isEmpty();

        Map<String, Object> retrieved = (Map<String, Object>) store.getSecret(connection);

        assertThat(retrieved)
            .containsEntry("apiKey", "secret-value")
            .containsEntry("extraField", 42);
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
    void testEnvironmentPlaceholderUsesConnectionEnvironment() {
        AwsSecretsManagerCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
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
        AwsSecretsManagerCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
        Property property = new Property();

        property.setEnvironment(Environment.STAGING.ordinal());

        environmentStore.storeSecret(property, Map.of("apiKey", "staging-value"));

        assertThat(readSecret("bytechef/public/staging/" + property.getCredentialRef())).contains("staging-value");
    }

    @Test
    void testEnvironmentPlaceholderUsesGlobalForPropertyWithoutEnvironment() {
        AwsSecretsManagerCredentialStore environmentStore = createStore("bytechef/{tenant}/{env}/{ref}");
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

    @ParameterizedTest
    @ValueSource(strings = {
        "ghp_plaintexttoken", "{\"apiKey\": ghp_plaintexttoken}", "[\"ghp_plaintexttoken\"]", "null"
    })
    void testMalformedSecretIsRefusedWithoutItsText(String secretString) {
        Connection connection = new Connection();

        connection.setCredentialRef(String.valueOf(UUID.randomUUID()));

        secretsManagerClient.createSecret(
            CreateSecretRequest.builder()
                .name("bytechef/public/development/" + connection.getCredentialRef())
                .secretString(secretString)
                .build());

        assertThatThrownBy(() -> store.getSecret(connection))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("is not a JSON object")
            .hasNoCause()
            .satisfies(exception -> assertThat(getStackTrace(exception)).doesNotContain("ghp_"));
    }

    @Test
    void testReadOnlyStoreDoesNotCacheAMiss() {
        AwsSecretsManagerCredentialStore readOnlyStore = createReadOnlyStore();
        Connection connection = new Connection();

        connection.setCredentialRef("provisioned-later");

        assertSecretNotFound(readOnlyStore, connection);

        store.storeSecret(connection, Map.of("apiKey", "provisioned"));

        assertThat(readOnlyStore.getSecret(connection)).isEqualTo(Map.of("apiKey", "provisioned"));
    }

    @Test
    void testReadOnlyStoreReadsAnEvictedSecretAgain() {
        AwsSecretsManagerCredentialStore readOnlyStore = createReadOnlyStore();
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
        AwsSecretsManagerCredentialStore readOnlyStore = createReadOnlyStore();
        Connection connection = new Connection();

        assertThatThrownBy(() -> readOnlyStore.storeSecret(connection, Map.of("apiKey", "value")))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);
        assertThatThrownBy(() -> readOnlyStore.deleteSecret(connection))
            .isInstanceOf(ReadOnlyCredentialStoreException.class);
    }

    @Test
    void testRefCannotReachAnotherTenant() {
        Connection connection = new Connection();

        TenantContext.runWithTenantId("000001", () -> store.storeSecret(connection, Map.of("apiKey", "tenant-one")));

        Connection probe = new Connection();

        probe.setCredentialRef("../../000001/development/" + connection.getCredentialRef());

        TenantContext.runWithTenantId(
            "000002", () -> assertThatThrownBy(() -> store.getSecret(probe))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("credentialRef"));
    }

    private static void assertSecretNotFound(CredentialStore credentialStore, Connection connection) {
        assertThatThrownBy(() -> credentialStore.getSecret(connection))
            .isInstanceOf(CredentialNotFoundException.class)
            .hasMessageContaining(connection.getCredentialRef());
    }

    private AwsSecretsManagerCredentialStore createReadOnlyStore() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.CredentialStore credentialStore = applicationProperties.getCredentialStore();

        ApplicationProperties.CredentialStore.Cache cache = credentialStore.getCache();

        cache.setTtl(Duration.ofMinutes(5));

        ApplicationProperties.CredentialStore.AwsSecretsManager awsSecretsManager =
            credentialStore.getAwsSecretsManager();

        awsSecretsManager.setReadOnly(true);

        return new AwsSecretsManagerCredentialStore(applicationProperties, objectMapper, secretsManagerClient);
    }

    private AwsSecretsManagerCredentialStore createStore(String pathTemplate) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.CredentialStore credentialStore = applicationProperties.getCredentialStore();

        credentialStore.setPathTemplate(pathTemplate);

        ApplicationProperties.CredentialStore.Cache cache = credentialStore.getCache();

        cache.setTtl(Duration.ofMinutes(5));

        return new AwsSecretsManagerCredentialStore(applicationProperties, objectMapper, secretsManagerClient);
    }

    private static String getStackTrace(Throwable throwable) {
        return ExceptionUtils.getStackTrace(throwable);
    }

    private String readSecret(String secretName) {
        try {
            GetSecretValueResponse getSecretValueResponse = secretsManagerClient.getSecretValue(
                GetSecretValueRequest.builder()
                    .secretId(secretName)
                    .build());

            return getSecretValueResponse.secretString();
        } catch (ResourceNotFoundException _) {
            return "";
        }
    }
}
