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

package com.bytechef.platform.credential.store.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
class CredentialStoreProviderCheckTest {

    private static final String PROVIDER = "bytechef.credential-store.external.provider=";

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withUserConfiguration(CredentialStoreTestConfiguration.class);

    @Test
    void testUnknownProviderFailsTheStartup() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee", PROVIDER + "hashicorp-valt")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("bytechef.credential-store.external.provider")
                    .hasMessageContaining("hashicorp-valt")
                    .hasMessageContaining("aws-secrets-manager, hashicorp-vault");
            });
    }

    @Test
    void testRegisteredExternalStoreStarts() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee", PROVIDER + "hashicorp-vault")
            .withBean("externalCredentialStore", CredentialStore.class, () -> {
                CredentialStore credentialStore = mock(CredentialStore.class);

                when(credentialStore.getType()).thenReturn(CredentialStoreType.HASHICORP_VAULT);

                return credentialStore;
            })
            .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void testUnsetOrBlankProviderStarts() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee")
            .run(context -> assertThat(context).hasNotFailed());
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee", PROVIDER)
            .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void testCommunityEditionIgnoresTheProvider() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ce", PROVIDER + "hashicorp-vault")
            .run(context -> assertThat(context).hasNotFailed());
    }

    @Configuration
    @ComponentScan("com.bytechef.platform.credential.store")
    static class CredentialStoreTestConfiguration {
    }
}
