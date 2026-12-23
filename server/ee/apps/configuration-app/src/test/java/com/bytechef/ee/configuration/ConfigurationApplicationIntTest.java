/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ConfigurationApplication.class)
@Import({
    PostgreSQLContainerConfiguration.class,
})
public class ConfigurationApplicationIntTest {

    @Autowired
    private List<CredentialStore> credentialStores;

    @Test
    void testContextLoads() {
        assertThat(credentialStores).extracting(CredentialStore::getType)
            .containsExactly(CredentialStoreType.DATABASE);
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=aws-secrets-manager",
            "spring.cloud.aws.region.static=us-east-1"
        })
    class AwsSecretsManager {

        @Autowired
        private List<CredentialStore> awsSecretsManagerCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(awsSecretsManagerCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.AWS_SECRETS_MANAGER, CredentialStoreType.DATABASE);
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=hashicorp-vault",
            "bytechef.credential-store.hashicorp-vault.token=test-token",
            "bytechef.credential-store.hashicorp-vault.uri=http://localhost:8200"
        })
    class HashiCorpVault {

        @Autowired
        private List<CredentialStore> hashiCorpVaultCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(hashiCorpVaultCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.DATABASE, CredentialStoreType.HASHICORP_VAULT);
        }
    }
}
