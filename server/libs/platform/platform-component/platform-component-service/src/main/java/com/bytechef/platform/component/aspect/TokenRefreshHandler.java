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

package com.bytechef.platform.component.aspect;

import static com.bytechef.component.definition.Authorization.ACCESS_TOKEN;
import static com.bytechef.component.definition.Authorization.EXPIRES_IN;
import static com.bytechef.component.definition.Authorization.REFRESH_TOKEN;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.Authorization.RefreshTokenResponse;
import com.bytechef.component.definition.Context;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.util.RefreshCredentialsUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * Handler responsible for refreshing OAuth2 credentials and managing credential status. This handler is used by the
 * TokenRefreshAspect to perform the actual credential refresh operation.
 *
 * @author Ivica Cardic
 */
@Component
public class TokenRefreshHandler {

    private static final Logger log = LoggerFactory.getLogger(TokenRefreshHandler.class);

    private static final String CACHE = TokenRefreshHandler.class.getName() + ".reentrantLock";

    private final CacheManager cacheManager;
    private final ConnectionDefinitionService connectionDefinitionService;
    private final List<CredentialStore> credentialStores;
    private final ConnectionService connectionService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public TokenRefreshHandler(
        CacheManager cacheManager, ConnectionDefinitionService connectionDefinitionService,
        List<CredentialStore> credentialStores, ConnectionService connectionService) {

        this.cacheManager = cacheManager;
        this.connectionDefinitionService = connectionDefinitionService;
        this.credentialStores = credentialStores;
        this.connectionService = connectionService;
    }

    /**
     * Checks if a token refresh should be attempted for the given exception.
     *
     * @param componentName       the name of the component
     * @param componentConnection the component connection containing authorization info
     * @param exception           the exception that occurred
     * @return true if refresh should be attempted, false otherwise
     */
    public boolean shouldRefresh(String componentName, ComponentConnection componentConnection, Exception exception) {
        if (componentConnection == null || componentConnection.authorizationType() == null ||
            exception.getMessage() == null) {

            return false;
        }

        if (!componentConnection.canCredentialsBeRefreshed()) {
            return false;
        }

        List<Object> refreshOn = connectionDefinitionService.getAuthorizationRefreshOn(
            componentName, componentConnection.version(),
            Objects.requireNonNull(componentConnection.authorizationType()));

        return RefreshCredentialsUtils.matches(refreshOn, exception);
    }

    /**
     * Refreshes the credentials for the given connection. For OAuth2 authorization code flows, this will refresh the
     * access token using the refresh token. For custom authorization types, this will acquire new credentials.
     *
     * @param componentConnection the component connection to refresh
     * @param context             the context for the refresh operation
     * @return a new ComponentConnection with the refreshed credentials
     * @throws RuntimeException if the refresh operation fails
     */
    public ComponentConnection refreshCredentials(ComponentConnection componentConnection, Context context) {
        Connection storedConnection = OptionalUtils.orElse(
            connectionService.fetchConnection(componentConnection.connectionId()), null);

        if (storedConnection != null && isReadOnlyStore(storedConnection.getCredentialStoreType())) {
            return reloadReadOnlyCredentials(componentConnection, storedConnection.getCredentialStoreType());
        }

        Connection connection;
        Map<String, ?> parameters;

        try {
            if (log.isTraceEnabled()) {
                log.trace(
                    "Getting refreshed credentials with oAuth2AuthorizationCode set to {}",
                    componentConnection.isAuthorizationOauth2AuthorizationCode());
            }

            if (componentConnection.isAuthorizationOauth2AuthorizationCode()) {
                RefreshTokenResponse refreshTokenResponse = connectionDefinitionService.executeRefresh(
                    componentConnection.componentName(), componentConnection.version(),
                    Objects.requireNonNull(componentConnection.authorizationType()),
                    componentConnection.getParameters(), context);

                parameters = new HashMap<>() {
                    {
                        put(ACCESS_TOKEN, refreshTokenResponse.accessToken());

                        if (Objects.nonNull(refreshTokenResponse.refreshToken())) {
                            put(REFRESH_TOKEN, refreshTokenResponse.refreshToken());
                        }

                        if (Objects.nonNull(refreshTokenResponse.expiresIn())) {
                            put(EXPIRES_IN, refreshTokenResponse.expiresIn());
                        }
                    }
                };

                if (log.isTraceEnabled()) {
                    log.trace("Refresh token execution executed");
                }
            } else {
                parameters = connectionDefinitionService.executeAcquire(
                    componentConnection.componentName(), componentConnection.version(),
                    Objects.requireNonNull(componentConnection.authorizationType()),
                    componentConnection.getParameters(), context);

                if (log.isTraceEnabled()) {
                    log.trace("Acquire executed");
                }
            }

            if (log.isTraceEnabled()) {
                log.trace("Credential refresh completed");
            }

            Cache cache = Objects.requireNonNull(cacheManager.getCache(CACHE));

            ReentrantLock reentrantLock = Validate.notNull(
                cache.get(
                    TenantCacheKeyUtils.getKey(componentConnection.connectionId()), () -> new ReentrantLock(true)),
                "reentrantLock");

            reentrantLock.lock();

            try {
                connection = connectionService.updateConnectionParameters(
                    componentConnection.connectionId(), parameters);
            } finally {
                reentrantLock.unlock();
            }
        } catch (Exception exception) {
            log.error(
                "Unable to complete refresh token procedure for connection {}", componentConnection.connectionId(),
                exception);

            markCredentialsInvalid(componentConnection.connectionId());

            throw exception;
        }

        return new ComponentConnection(
            componentConnection.componentName(), connection.getConnectionVersion(), componentConnection.connectionId(),
            connection.getParameters(), connection.getAuthorizationType());
    }

    /**
     * Marks the credentials for the given connection as invalid.
     *
     * @param connectionId the ID of the connection to mark as invalid
     */
    private void markCredentialsInvalid(long connectionId) {
        try {
            connectionService.updateConnectionCredentialStatus(connectionId, Connection.CredentialStatus.INVALID);
        } catch (RuntimeException exception) {
            log.error("Unable to mark credentials of connection {} as invalid", connectionId, exception);
        }
    }

    private ComponentConnection reloadReadOnlyCredentials(
        ComponentConnection componentConnection, CredentialStoreType credentialStoreType) {

        long connectionId = componentConnection.connectionId();

        Connection connection = connectionService.reloadConnection(connectionId);

        if (Objects.equals(connection.getParameters(), componentConnection.getParameters())) {
            log.warn(
                "The credentials of connection {} were rejected and credential store {} is read-only, so they can't " +
                    "be refreshed",
                connectionId, credentialStoreType);

            connectionService.updateConnectionCredentialStatus(connectionId, Connection.CredentialStatus.INVALID);
        } else {
            log.info(
                "Credential store {} holds newer credentials for connection {}", credentialStoreType, connectionId);
        }

        return new ComponentConnection(
            componentConnection.componentName(), connection.getConnectionVersion(), connectionId,
            connection.getParameters(), connection.getAuthorizationType());
    }

    private boolean isReadOnlyStore(CredentialStoreType credentialStoreType) {
        return credentialStores.stream()
            .anyMatch(store -> store.getType() == credentialStoreType && store.isReadOnly());
    }
}
