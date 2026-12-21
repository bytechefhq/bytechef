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

package com.bytechef.platform.oauth2.authorizationserver.service;

import com.bytechef.platform.oauth2.authorizationserver.annotation.ConditionalOnOauth2AuthorizationServerEnabled;
import com.bytechef.platform.oauth2.authorizationserver.domain.OAuth2ConsentClient;
import com.bytechef.platform.oauth2.authorizationserver.domain.RegisteredClientInfo;
import com.bytechef.platform.oauth2.authorizationserver.tenant.TenantScope;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.net.URISyntaxException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnOauth2AuthorizationServerEnabled
public class RegisteredClientServiceImpl implements RegisteredClientService {

    private static final String SELECT_CONSENT_CLIENT =
        "SELECT client_id, client_name, redirect_uris FROM oauth2_registered_client WHERE client_id = ?";

    private static final String SELECT_GRANT_COUNTS =
        """
            SELECT registered_client_id, COUNT(DISTINCT principal_name) AS grant_count
            FROM oauth2_authorization
            WHERE access_token_expires_at > CURRENT_TIMESTAMP OR refresh_token_expires_at > CURRENT_TIMESTAMP
            GROUP BY registered_client_id""";

    private static final String SELECT_GRANTED_SCOPES =
        """
            SELECT DISTINCT registered_client_id, authorized_scopes
            FROM oauth2_authorization
            WHERE access_token_expires_at > CURRENT_TIMESTAMP OR refresh_token_expires_at > CURRENT_TIMESTAMP""";

    private static final String SELECT_REGISTERED_CLIENTS =
        """
            SELECT id, client_id, client_name, client_id_issued_at, scopes, authorization_grant_types, redirect_uris
            FROM oauth2_registered_client
            ORDER BY client_id_issued_at DESC""";

    private final JdbcOperations jdbcOperations;

    @SuppressFBWarnings("EI2")
    public RegisteredClientServiceImpl(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    @Transactional
    public boolean deleteRegisteredClient(String id) {
        jdbcOperations.update("DELETE FROM oauth2_authorization WHERE registered_client_id = ?", id);
        jdbcOperations.update("DELETE FROM oauth2_authorization_consent WHERE registered_client_id = ?", id);

        int deletedCount = TenantScope.call(
            TenantContext.DEFAULT_TENANT_ID,
            () -> jdbcOperations.update("DELETE FROM oauth2_registered_client WHERE id = ?", id));

        return deletedCount > 0;
    }

    @Override
    public Optional<OAuth2ConsentClient> fetchConsentClient(String clientId) {
        List<OAuth2ConsentClient> consentClients = TenantScope.call(
            TenantContext.DEFAULT_TENANT_ID,
            () -> jdbcOperations.query(
                SELECT_CONSENT_CLIENT, (resultSet, rowNum) -> mapConsentClient(resultSet), clientId));

        return consentClients.stream()
            .findFirst();
    }

    @Override
    public List<RegisteredClientInfo> getRegisteredClients(boolean deletable) {
        Map<String, Integer> grantCounts = getGrantCounts();
        Map<String, List<String>> grantedScopes = getGrantedScopes();

        return TenantScope.call(
            TenantContext.DEFAULT_TENANT_ID,
            () -> jdbcOperations.query(
                SELECT_REGISTERED_CLIENTS,
                (resultSet, rowNum) -> mapRegisteredClient(resultSet, grantCounts, grantedScopes, deletable)));
    }

    private Map<String, Integer> getGrantCounts() {
        Map<String, Integer> grantCounts = new HashMap<>();

        jdbcOperations.query(
            SELECT_GRANT_COUNTS,
            resultSet -> {
                grantCounts.put(resultSet.getString("registered_client_id"), resultSet.getInt("grant_count"));
            });

        return grantCounts;
    }

    private Map<String, List<String>> getGrantedScopes() {
        Map<String, Set<String>> grantedScopeSets = new HashMap<>();

        jdbcOperations.query(
            SELECT_GRANTED_SCOPES,
            resultSet -> {
                Set<String> scopes = grantedScopeSets.computeIfAbsent(
                    resultSet.getString("registered_client_id"), registeredClientId -> new TreeSet<>());

                scopes.addAll(splitCommaSeparated(resultSet.getString("authorized_scopes")));
            });

        Map<String, List<String>> grantedScopes = new HashMap<>();

        for (Map.Entry<String, Set<String>> entry : grantedScopeSets.entrySet()) {
            grantedScopes.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        return grantedScopes;
    }

    private static OAuth2ConsentClient mapConsentClient(ResultSet resultSet) throws SQLException {
        List<String> redirectHosts = splitCommaSeparated(resultSet.getString("redirect_uris"))
            .stream()
            .map(RegisteredClientServiceImpl::getRedirectHost)
            .distinct()
            .toList();

        return new OAuth2ConsentClient(
            resultSet.getString("client_id"), resultSet.getString("client_name"), redirectHosts);
    }

    private static String getRedirectHost(String redirectUri) {
        try {
            URI uri = new URI(redirectUri);

            String host = uri.getHost();

            if (host != null) {
                return host;
            }

            String scheme = uri.getScheme();

            if (scheme != null) {
                return scheme + ":";
            }
        } catch (URISyntaxException uriSyntaxException) {
            return redirectUri;
        }

        return redirectUri;
    }

    private static RegisteredClientInfo mapRegisteredClient(
        ResultSet resultSet, Map<String, Integer> grantCounts, Map<String, List<String>> grantedScopes,
        boolean deletable) throws SQLException {

        String id = resultSet.getString("id");
        Timestamp clientIdIssuedAt = resultSet.getTimestamp("client_id_issued_at");

        return new RegisteredClientInfo(
            id, resultSet.getString("client_id"), resultSet.getString("client_name"),
            clientIdIssuedAt == null ? null : clientIdIssuedAt.toInstant(),
            splitCommaSeparated(resultSet.getString("scopes")), grantedScopes.getOrDefault(id, List.of()),
            splitCommaSeparated(resultSet.getString("authorization_grant_types")),
            splitCommaSeparated(resultSet.getString("redirect_uris")), grantCounts.getOrDefault(id, 0), deletable);
    }

    private static List<String> splitCommaSeparated(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }

        return Arrays.stream(value.split(","))
            .map(String::trim)
            .filter(item -> !item.isEmpty())
            .toList();
    }
}
