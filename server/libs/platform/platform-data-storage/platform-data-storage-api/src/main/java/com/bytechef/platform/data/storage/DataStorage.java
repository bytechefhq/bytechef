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

package com.bytechef.platform.data.storage;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * @author Ivica Cardic
 */
public interface DataStorage {

    void delete(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    void deleteScopeData(DataStorageScope scope, String scopeId, PlatformType type);

    <T> Optional<T> fetch(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    <T> T get(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    <T> Map<String, T> getAll(
        String componentName, DataStorageScope scope, String scopeId, long environmentId, PlatformType type);

    /**
     * Returns the scope ids that have a value last changed before the date. A provider that does not know when a value
     * was changed returns all of them.
     *
     * @throws UnsupportedOperationException if the provider cannot list its values
     */
    default Set<String> getScopeIds(DataStorageScope scope, PlatformType type, Instant lastModifiedDateBefore) {
        throw new UnsupportedOperationException();
    }

    void put(
        String componentName, DataStorageScope scope, String scopeId, String key, Object value, long environmentId,
        PlatformType type);

    <T> T update(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type, Function<Optional<T>, T> updater);
}
