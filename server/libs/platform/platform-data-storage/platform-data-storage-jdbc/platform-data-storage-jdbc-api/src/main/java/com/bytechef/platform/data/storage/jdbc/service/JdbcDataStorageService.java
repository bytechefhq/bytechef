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

package com.bytechef.platform.data.storage.jdbc.service;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.data.storage.jdbc.domain.DataEntryVersion;
import com.bytechef.platform.data.storage.jdbc.domain.VersionedValue;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface JdbcDataStorageService {

    void delete(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    void deleteScopeData(DataStorageScope scope, String scopeId, PlatformType type);

    <T> Optional<T> fetch(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    <T> Optional<VersionedValue<T>> fetchVersioned(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    <T> T get(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type);

    <T> Map<String, T> getAll(
        String componentName, DataStorageScope scope, String scopeId, long environmentId, PlatformType type);

    /**
     * Returns the scope ids that have a value last changed before the date.
     */
    Set<String> getScopeIds(DataStorageScope scope, PlatformType type, Instant lastModifiedDateBefore);

    void put(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId, PlatformType type,
        Object value);

    boolean putIfVersion(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId, PlatformType type,
        Object value, @Nullable DataEntryVersion expectedVersion);
}
