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

package com.bytechef.platform.credential.store;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
public final class CredentialSecretCleanup {

    private static final Logger log = LoggerFactory.getLogger(CredentialSecretCleanup.class);

    private CredentialSecretCleanup() {
    }

    public static void deleteAfterCommit(CredentialStore store, CredentialSecret secret) {
        if (store.isReadOnly()) {
            return;
        }

        SecretSnapshot snapshot = SecretSnapshot.of(secret);

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            store.deleteSecret(snapshot);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                delete(store, snapshot);
            }
        });
    }

    public static void deleteOnRollback(CredentialStore store, CredentialSecret secret) {
        if (store.isReadOnly() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }

        SecretSnapshot snapshot = SecretSnapshot.of(secret);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    delete(store, snapshot);
                }
            }
        });
    }

    private static void delete(CredentialStore store, SecretSnapshot snapshot) {
        try {
            store.deleteSecret(snapshot);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to delete the {} secret with credentialRef={}", store.getType(), snapshot.credentialRef(),
                exception);
        }
    }

    private record SecretSnapshot(
        @Nullable String credentialRef, CredentialStoreType credentialStoreType,
        @Nullable Integer secretEnvironmentId) implements CredentialSecret {

        static SecretSnapshot of(CredentialSecret secret) {
            return new SecretSnapshot(
                secret.getCredentialRef(), secret.getCredentialStoreType(), secret.getSecretEnvironmentId());
        }

        @Override
        public @Nullable String getCredentialRef() {
            return credentialRef;
        }

        @Override
        public void setCredentialRef(@Nullable String credentialRef) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<String, ?> getPayload() {
            return Map.of();
        }

        @Override
        public void setPayload(Map<String, ?> payload) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CredentialStoreType getCredentialStoreType() {
            return credentialStoreType;
        }

        @Override
        public void setCredentialStoreType(CredentialStoreType credentialStoreType) {
            throw new UnsupportedOperationException();
        }

        @Override
        public @Nullable Integer getSecretEnvironmentId() {
            return secretEnvironmentId;
        }
    }
}
