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

package com.bytechef.platform.data.storage.file.storage.config;

import static com.bytechef.config.ApplicationProperties.DataStorage.Provider;

import com.bytechef.file.storage.FileStorageServiceRegistry;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.annotation.ConditionalOnDataStorageProviderAws;
import com.bytechef.platform.data.storage.annotation.ConditionalOnDataStorageProviderFilesystem;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.data.storage.file.storage.facade.FileDataStorageFacade;
import com.bytechef.platform.data.storage.file.storage.facade.FileDataStorageFacadeImpl;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@Configuration
public class FileDataStorageConfiguration {

    @Bean
    @ConditionalOnDataStorageProviderAws
    DataStorage awsFileStorageDataStorageService(
        FileStorageServiceRegistry fileStorageServiceRegistry, ObjectMapper objectMapper) {

        return new DataStorageImpl(
            new FileDataStorageFacadeImpl(
                fileStorageServiceRegistry.getFileStorageService(Provider.AWS.name()), objectMapper));
    }

    @Bean
    @ConditionalOnDataStorageProviderFilesystem
    DataStorage filesystemFileStorageDataStorageService(
        FileStorageServiceRegistry fileStorageServiceRegistry, ObjectMapper objectMapper) {

        return new DataStorageImpl(
            new FileDataStorageFacadeImpl(
                fileStorageServiceRegistry.getFileStorageService(Provider.FILESYSTEM.name()), objectMapper));
    }

    private record DataStorageImpl(FileDataStorageFacade fileDataStorageFacade) implements DataStorage {

        @Override
        public <T> Optional<T> fetch(
            String componentName, DataStorageScope scope, String scopeId,
            String key, long environmentId, PlatformType type) {

            return fileDataStorageFacade.fetch(componentName, scope, scopeId, key, environmentId, type);
        }

        @Override
        public <T> T get(
            String componentName, DataStorageScope scope, String scopeId,
            String key, long environmentId, PlatformType type) {

            return fileDataStorageFacade.get(componentName, scope, scopeId, key, environmentId, type);
        }

        @Override
        public <T> Map<String, T> getAll(
            String componentName, DataStorageScope scope, String scopeId, long environmentId,
            PlatformType type) {

            return fileDataStorageFacade.getAll(componentName, scope, scopeId, environmentId, type);
        }

        @Override
        public Set<String> getScopeIds(
            DataStorageScope scope, PlatformType type, Instant lastModifiedDateBefore) {

            return fileDataStorageFacade.getScopeIds(scope, type);
        }

        @Override
        public void put(
            String componentName, DataStorageScope scope, String scopeId,
            String key, Object value, long environmentId, PlatformType type) {

            fileDataStorageFacade.put(componentName, scope, scopeId, key, value, environmentId, type);
        }

        @Override
        public <T> T update(
            String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
            PlatformType type, Function<Optional<T>, T> updater) {

            return fileDataStorageFacade.update(componentName, scope, scopeId, key, environmentId, type, updater);
        }

        @Override
        public void delete(
            String componentName, DataStorageScope scope, String scopeId,
            String key, long environmentId, PlatformType type) {

            fileDataStorageFacade.delete(componentName, scope, scopeId, key, environmentId, type);
        }

        @Override
        public void deleteScopeData(DataStorageScope scope, String scopeId, PlatformType type) {
            fileDataStorageFacade.deleteScopeData(scope, scopeId, type);
        }
    }
}
