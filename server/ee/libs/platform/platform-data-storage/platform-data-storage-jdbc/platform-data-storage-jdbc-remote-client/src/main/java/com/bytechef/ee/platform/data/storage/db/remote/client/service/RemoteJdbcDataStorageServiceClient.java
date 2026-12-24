/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.data.storage.db.remote.client.service;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.data.storage.jdbc.domain.DataEntryVersion;
import com.bytechef.platform.data.storage.jdbc.domain.VersionedValue;
import com.bytechef.platform.data.storage.jdbc.service.JdbcDataStorageService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class RemoteJdbcDataStorageServiceClient implements JdbcDataStorageService {

    private static final String EXECUTION_APP = "execution-app";
    private static final String DATA_STORAGE_SERVICE = "/remote/jdbc-data-storage-service";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteJdbcDataStorageServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public void delete(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type) {
        loadBalancedRestClient.delete(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE
                    + "/delete/{componentName}/{scope}/{scopeId}/{key}/{environment}/{type}")
                .build(componentName, scope, scopeId, key, environmentId, type));
    }

    @Override
    public void deleteScopeData(DataStorageScope scope, String scopeId, PlatformType type) {
        loadBalancedRestClient.delete(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE + "/delete-scope-data/{scope}/{scopeId}/{type}")
                .build(scope, scopeId, type));
    }

    @Override
    public <T> Optional<T> fetch(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type) {

        return fetchValue(componentName, scope, scopeId, key, environmentId, type);
    }

    @Override
    public <T> T get(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type) {
        Optional<T> valueOptional = fetchValue(componentName, scope, scopeId, key, environmentId, type);

        return valueOptional.orElseThrow();
    }

    @Override
    public <T> Map<String, T> getAll(
        String componentName, DataStorageScope scope, String scopeId, long environmentId, PlatformType type) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<String> getScopeIds(DataStorageScope scope, PlatformType type, Instant lastModifiedDateBefore) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE + "/get-scope-ids/{scope}/{type}")
                .queryParam("lastModifiedDateBefore", lastModifiedDateBefore)
                .build(scope, type),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public void
        put(
            String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
            PlatformType type,
            Object value) {
        loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE
                    + "/save-value/{componentName}/{scope}/{scopeId}/{key}/{environment}/{type}")
                .build(componentName, scope, scopeId, key, environmentId, type),
            Collections.singletonMap("value", value));
    }

    @Override
    public <T> Optional<VersionedValue<T>> fetchVersioned(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId,
        PlatformType type) {

        return Optional.ofNullable(loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE
                    + "/fetch-versioned/{componentName}/{scope}/{scopeId}/{key}/{environment}/{type}")
                .build(componentName, scope, scopeId, key, environmentId, type),
            new ParameterizedTypeReference<VersionedValue<T>>() {}));
    }

    @Override
    public boolean putIfVersion(
        String componentName, DataStorageScope scope, String scopeId, String key, long environmentId, PlatformType type,
        Object value, @Nullable DataEntryVersion expectedVersion) {

        Boolean result = loadBalancedRestClient.put(
            uriBuilder -> {
                uriBuilder
                    .host(EXECUTION_APP)
                    .path(DATA_STORAGE_SERVICE
                        + "/put-if-version/{componentName}/{scope}/{scopeId}/{key}/{environment}/{type}");

                if (expectedVersion != null) {
                    uriBuilder.queryParam("expectedId", expectedVersion.id());
                    uriBuilder.queryParam("expectedVersion", expectedVersion.version());
                }

                return uriBuilder.build(componentName, scope, scopeId, key, environmentId, type);
            },
            Collections.singletonMap("value", value), Boolean.class);

        return Boolean.TRUE.equals(result);
    }

    private <T> Optional<T>
        fetchValue(
            String componentName, DataStorageScope scope, String scopeId, String key, long environment,
            PlatformType type) {

        // the value is wrapped, because a text would be sent and read as JSON

        Map<String, T> body = loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(DATA_STORAGE_SERVICE
                    + "/fetch-value/{componentName}/{scope}/{scopeId}/{key}/{environment}/{type}")
                .build(componentName, scope, scopeId, key, environment, type),
            new ParameterizedTypeReference<>() {});

        return Optional.ofNullable(body == null ? null : body.get("value"));
    }
}
