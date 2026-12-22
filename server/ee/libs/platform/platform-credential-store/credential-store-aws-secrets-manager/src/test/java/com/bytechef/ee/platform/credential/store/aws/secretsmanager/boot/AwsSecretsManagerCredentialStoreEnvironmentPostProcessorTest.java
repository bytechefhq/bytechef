/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.aws.secretsmanager.boot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AwsSecretsManagerCredentialStoreEnvironmentPostProcessorTest {

    @Test
    void testProviderNameIsNotCaseSensitive() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("bytechef.edition", "EE")
            .withProperty("bytechef.credential-store.external.provider", "AWS-Secrets-Manager");

        AwsSecretsManagerCredentialStoreEnvironmentPostProcessor environmentPostProcessor =
            new AwsSecretsManagerCredentialStoreEnvironmentPostProcessor();

        environmentPostProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("spring.cloud.aws.secretsmanager.enabled", Boolean.class)).isTrue();
    }
}
