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

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.credential.store.CredentialSecret;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * @author Ivica Cardic
 */
public class TestExternalConnectionCredentialStore implements CredentialStore {

    private final Map<String, Map<String, Object>> cachedSecrets = new ConcurrentHashMap<>();
    private final Set<String> failingRefs = ConcurrentHashMap.newKeySet();
    private final Map<String, Map<String, Object>> secrets = new ConcurrentHashMap<>();
    private final List<Integer> versionsAtWrite = new CopyOnWriteArrayList<>();
    private boolean readOnly;

    public void clear() {
        cachedSecrets.clear();
        failingRefs.clear();
        secrets.clear();
        versionsAtWrite.clear();
    }

    public int getLastVersionAtWrite() {
        return versionsAtWrite.getLast();
    }

    public void failOnRead(String ref) {
        failingRefs.add(ref);
    }

    public Map<String, ?> getStoredSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        return ref == null ? Map.of() : secrets.getOrDefault(getKey(secret, ref), Map.of());
    }

    public int getSecretCount() {
        return secrets.size();
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }

    @Override
    public CredentialStoreType getType() {
        return CredentialStoreType.HASHICORP_VAULT;
    }

    @Override
    public boolean isReadOnly() {
        return readOnly;
    }

    @Override
    public Map<String, ?> getSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (ref == null) {
            return Map.of();
        }

        if (failingRefs.contains(ref)) {
            throw new IllegalStateException("Failed to fetch secret " + ref);
        }

        String key = getKey(secret, ref);

        Map<String, Object> payload = readOnly ? cachedSecrets.computeIfAbsent(key, secrets::get) : secrets.get(key);

        if (payload == null) {
            throw new CredentialNotFoundException(getType(), ref);
        }

        return payload;
    }

    @Override
    public void storeSecret(CredentialSecret secret, Map<String, ?> payload) {
        String ref = secret.getCredentialRef();

        if (ref == null) {
            ref = UUID.randomUUID()
                .toString();

            secret.setCredentialRef(ref);
        }

        secrets.put(getKey(secret, ref), new HashMap<>(payload));

        if (secret instanceof Connection connection) {
            versionsAtWrite.add(connection.getVersion());
        }

        secret.setPayload(Map.of());
    }

    @Override
    public void deleteSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (ref != null) {
            secrets.remove(getKey(secret, ref));
        }
    }

    @Override
    public boolean hasSecret(CredentialSecret secret) {
        return !getStoredSecret(secret).isEmpty();
    }

    @Override
    public void evictSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (ref != null) {
            cachedSecrets.remove(getKey(secret, ref));
        }
    }

    private static String getKey(CredentialSecret secret, String ref) {
        return secret.getSecretEnvironmentId() + "/" + ref;
    }
}
