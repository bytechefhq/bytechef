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

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class CredentialStoreProviderCheck implements InitializingBean {

    private static final String PROVIDER_PROPERTY = "bytechef.credential-store.external.provider";

    private final List<CredentialStore> credentialStores;
    private final String provider;

    CredentialStoreProviderCheck(
        List<CredentialStore> credentialStores, @Value("${" + PROVIDER_PROPERTY + ":}") String provider) {

        this.credentialStores = List.copyOf(credentialStores);
        this.provider = provider;
    }

    @Override
    public void afterPropertiesSet() {
        if (StringUtils.isBlank(provider)) {
            return;
        }

        boolean externalStoreRegistered = credentialStores.stream()
            .anyMatch(credentialStore -> credentialStore.getType() != CredentialStoreType.DATABASE);

        if (!externalStoreRegistered) {
            throw new IllegalStateException(
                ("No credential store is available for %s=%s. Allowed values: aws-secrets-manager, hashicorp-vault. " +
                    "Leave it empty to keep credentials in the database.").formatted(PROVIDER_PROPERTY, provider));
        }
    }
}
