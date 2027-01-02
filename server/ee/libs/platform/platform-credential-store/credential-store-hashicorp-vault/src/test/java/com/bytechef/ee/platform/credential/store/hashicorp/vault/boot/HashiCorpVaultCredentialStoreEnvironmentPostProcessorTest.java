/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.hashicorp.vault.boot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class HashiCorpVaultCredentialStoreEnvironmentPostProcessorTest {

    @Test
    void testProviderNameIsNotCaseSensitive() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("bytechef.edition", "EE")
            .withProperty("bytechef.credential-store.external.provider", "HashiCorp-Vault")
            .withProperty("bytechef.credential-store.hashicorp-vault.uri", "http://vault:8200");

        HashiCorpVaultCredentialStoreEnvironmentPostProcessor environmentPostProcessor =
            new HashiCorpVaultCredentialStoreEnvironmentPostProcessor();

        environmentPostProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("vault.uri")).isEqualTo("http://vault:8200");
    }
}
