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

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.credential.store.CredentialStoreType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ConnectionService {
    Connection create(Connection connection);

    Connection create(
        @Nullable AuthorizationType authorizationType, String componentName, int connectionVersion,
        int environmentId, String name, Map<String, Object> parameters, PlatformType type);

    void delete(long id);

    Connection getConnection(long id);

    Optional<Connection> fetchConnection(long id);

    default boolean isCredentialReadOnly(long id) {
        return false;
    }

    default Connection reloadConnection(long id) {
        return getConnection(id);
    }

    List<Connection> getConnections(PlatformType type);

    List<Connection> getConnections(String componentName, int version, PlatformType type);

    List<Connection> getConnections(
        String componentName, Integer connectionVersion, Long tagId, Long environmentId, PlatformType type);

    List<Connection> getConnections(List<Long> connectionIds);

    Connection update(long id, List<Long> tagIds);

    Connection update(long id, String name, List<Long> tagIds, int version);

    /**
     * Updates a connection's name, tags and parameters in one write, rejected when {@code version} is stale.
     */
    Connection update(long id, String name, List<Long> tagIds, Map<String, ?> parameters, int version);

    Connection registerExisting(
        Connection connection, CredentialStoreType storeType, String credentialRef);

    Connection updateConnectionCredentialStatus(long connectionId, Connection.CredentialStatus status);

    Connection updateConnectionStatus(long connectionId, ConnectionStatus status);

    Connection updateCreatedBy(long id, String newCreatedBy);

    Connection updateConnectionParameters(long connectionId, Map<String, ?> parameters);

    Connection replaceConnectionParameters(long connectionId, Map<String, ?> parameters);

    /**
     * Replaces a connection's parameters, rejected when {@code version} is stale.
     */
    Connection replaceConnectionParameters(long connectionId, Map<String, ?> parameters, int version);

}
