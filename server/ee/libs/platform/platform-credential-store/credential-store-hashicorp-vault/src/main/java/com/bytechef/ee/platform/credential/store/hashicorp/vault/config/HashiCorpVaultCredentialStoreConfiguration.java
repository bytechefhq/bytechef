/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.hashicorp.vault.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.credential.store.hashicorp.vault.HashiCorpVaultCredentialStore;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.vault.config.EnvironmentVaultConfiguration;
import org.springframework.vault.core.VaultTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(
    prefix = "bytechef.credential-store.external", name = "provider", havingValue = "hashicorp-vault")
@Import(EnvironmentVaultConfiguration.class)
public class HashiCorpVaultCredentialStoreConfiguration {

    @Bean
    HashiCorpVaultCredentialStore hashiCorpVaultCredentialStore(
        ApplicationProperties applicationProperties, VaultTemplate vaultTemplate) {

        return new HashiCorpVaultCredentialStore(applicationProperties, vaultTemplate);
    }
}
