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

package com.bytechef.platform.connection.facade;

import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.Authorization.CLIENT_SECRET;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.AuthorizationCallbackResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.exception.ConnectionErrorType;
import com.bytechef.platform.connection.security.ConnectionOwnershipExemption;
import com.bytechef.platform.connection.security.ConnectionSecrets;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.connection.usage.ConnectionUsageChecker;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.oauth2.domain.OAuth2AuthorizationContext;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import com.bytechef.platform.oauth2.service.OAuth2AuthorizationContextService;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ConnectionFacadeImpl implements ConnectionFacade {

    private static final Logger log = LoggerFactory.getLogger(ConnectionFacadeImpl.class);

    private static final String ISSUER_PARAMETER_NAME = "iss";

    private static final List<String> DISCOVERY_PARAMETER_NAMES = List.of(
        CLIENT_SECRET, Authorization.REFRESH_URL, Authorization.TOKEN_URL, Authorization.AUTHORIZATION_URL,
        Authorization.TOKEN_ENDPOINT_AUTH_METHOD, Authorization.RESOURCE);

    private final ConnectionDefinitionService connectionDefinitionService;
    private final ObjectProvider<ConnectionOwnershipExemption> connectionOwnershipExemptionProvider;
    private final ConnectionService connectionService;
    private final List<ConnectionUsageChecker> connectionUsageCheckers;
    private final boolean eeEdition;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final MeterRegistry meterRegistry;
    private final OAuth2AuthorizationContextService oAuth2AuthorizationContextService;
    private final OAuth2Service oAuth2Service;
    private final TagService tagService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI2"
    })
    public ConnectionFacadeImpl(
        ConnectionDefinitionService connectionDefinitionService,
        ObjectProvider<ConnectionOwnershipExemption> connectionOwnershipExemptionProvider,
        ConnectionService connectionService, @Value("${bytechef.edition:CE}") String edition,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        OAuth2AuthorizationContextService oAuth2AuthorizationContextService, OAuth2Service oAuth2Service,
        TagService tagService, WorkflowTestConfigurationService workflowTestConfigurationService,
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        ObjectProvider<ConnectionUsageChecker> connectionUsageCheckerProvider) {

        this.connectionDefinitionService = connectionDefinitionService;
        this.connectionOwnershipExemptionProvider = connectionOwnershipExemptionProvider;
        this.connectionService = connectionService;
        this.connectionUsageCheckers = connectionUsageCheckerProvider.orderedStream()
            .toList();
        validateEdition(edition);
        this.eeEdition = "EE".equalsIgnoreCase(edition);
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
        this.oAuth2AuthorizationContextService = oAuth2AuthorizationContextService;
        this.oAuth2Service = oAuth2Service;
        this.tagService = tagService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    /**
     * Overwrite the requested visibility, logging when the two differ so the divergence from the request body shows up
     * in audit/ops review rather than being silent.
     */
    private void forceVisibility(Connection connection, ResourceVisibility forced, PlatformType type) {
        ResourceVisibility requested = connection.getVisibility();

        if (requested != forced && log.isInfoEnabled()) {
            log.info(
                "Forcing {} visibility for connection (requested={}, platformType={}, eeEdition={})",
                forced, requested, type, eeEdition);
        }

        connection.setVisibility(forced);
    }

    /**
     * Fail loud at startup when {@code bytechef.edition} is set to an unknown value so an accidental misconfiguration
     * (e.g. {@code Enterprise}, {@code ee }, a typo) does not silently disable EE features by falling through the
     * {@code "EE".equalsIgnoreCase(edition)} check.
     */
    private static void validateEdition(String edition) {
        if (edition == null
            || !("CE".equalsIgnoreCase(edition) || "EE".equalsIgnoreCase(edition))) {
            throw new IllegalStateException(
                "bytechef.edition must be CE or EE (case-insensitive); got '" + edition + "'");
        }
    }

    @Override
    public long create(ConnectionDTO connectionDTO, PlatformType type) {
        Connection connection = connectionDTO.toConnection();

        // Two overrides that ignore the request body entirely. The UI gates these surfaces too, but only a
        // facade-level override stops a hand-crafted request.
        //
        // EMBEDDED: a connection belongs to a connected user — an end user of a customer's product — not to a
        // workspace member, so "visible to the whole workspace" has no meaning and WORKSPACE would be wrong in a
        // way that crosses customers. PRIVATE is the value that cannot widen anything if a query reaches the row
        // by another path.
        //
        // CE: there is no authorization boundary between workspace members and no visibility picker, so every
        // connection is workspace-visible.
        if (type == PlatformType.EMBEDDED) {
            forceVisibility(connection, ResourceVisibility.PRIVATE, type);
        } else if (!eeEdition) {
            forceVisibility(connection, ResourceVisibility.WORKSPACE, type);
        }

        connection.setType(type);

        resolveOAuth2AuthorizationCode(connection);

        removeTransientOAuth2Parameters(connection);

        List<Tag> tags = checkTags(connectionDTO.tags());

        if (!tags.isEmpty()) {
            connection.setTags(tags);
        }

        connection = connectionService.create(connection);

        return connection.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public void checkDeletable(Long id) {
        Connection connection = connectionService.getConnection(id);

        validateOwnerOrAdmin(connection);

        List<String> usages = describeUsages(id);

        if (!usages.isEmpty() || isUsedByWorkflows(id, connection.getType())) {
            throw new ConfigurationException(
                usages.isEmpty()
                    ? "Connection id=%s is used".formatted(id)
                    : "Connection id=%s is used by %s".formatted(id, String.join(", ", usages)),
                ConnectionErrorType.CONNECTION_IS_USED);
        }
    }

    @Override
    public void delete(Long id) {
        delete(id, () -> {});
    }

    @Override
    public void delete(Long id, Runnable releaseReferences) {
        checkDeletable(id);

        releaseReferences.run();

        connectionService.delete(id);
    }

    @Override
    public void replaceAuthorizationParameters(long id, Map<String, ?> parameters) {
        validateSecretOwner(connectionService.getConnection(id));

        connectionService.replaceConnectionParameters(
            id, getResolvedAuthorizationParameters(id, parameters));

        connectionService.updateConnectionCredentialStatus(id, Connection.CredentialStatus.VALID);
    }

    @Override
    public void replaceAuthorizationParameters(long id, Map<String, ?> parameters, int version) {
        validateOwnerOrAdmin(connectionService.getConnection(id));

        connectionService.replaceConnectionParameters(
            id, getResolvedAuthorizationParameters(id, parameters), version);

        connectionService.updateConnectionCredentialStatus(id, Connection.CredentialStatus.VALID);
    }

    @Override
    public void updateCredentials(long id, Map<String, ?> parameters, int version) {
        Connection connection = connectionService.getConnection(id);

        if (connection.getStatus() != ConnectionStatus.ACTIVE) {
            throw new ConfigurationException(
                "Credentials cannot be replaced on a connection with status %s".formatted(connection.getStatus()),
                ConnectionErrorType.INVALID_CONNECTION);
        }

        if (connection.getVersion() != version) {
            throw new ConfigurationException(
                "Connection id=%s was modified by someone else; reload and try again".formatted(id),
                ConnectionErrorType.INVALID_CONNECTION);
        }

        replaceAuthorizationParameters(id, parameters, version);
    }

    private Map<String, ?> getResolvedAuthorizationParameters(long id, Map<String, ?> parameters) {
        Connection connection = getConnectionWithReplacedAuthorizationParameters(id, parameters);

        resolveOAuth2AuthorizationCode(connection);

        removeTransientOAuth2Parameters(connection);

        return connection.getParameters();
    }

    private Connection getConnectionWithReplacedAuthorizationParameters(long id, Map<String, ?> parameters) {
        Connection connection = connectionService.getConnection(id);

        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionConnectionDefinition(
            connection.getComponentName(), connection.getConnectionVersion());

        List<String> connectionPropertyNames = CollectionUtils.stream(connectionDefinition.getProperties())
            .map(BaseProperty::getName)
            .toList();

        Map<String, ?> storedParameters = connection.getParameters();
        Map<String, Object> replacedParameters = new HashMap<>();

        for (String connectionPropertyName : connectionPropertyNames) {
            if (storedParameters.containsKey(connectionPropertyName)) {
                replacedParameters.put(connectionPropertyName, storedParameters.get(connectionPropertyName));
            }
        }

        replacedParameters.putAll(parameters);

        connection.setParameters(replacedParameters);

        return connection;
    }

    private void resolveOAuth2AuthorizationCode(Connection connection) {
        if (connection.getAuthorizationType() == null || !connection.containsParameter(Authorization.CODE)) {
            return;
        }

        AuthorizationType authorizationType = connectionDefinitionService.getAuthorizationType(
            connection.getComponentName(), connection.getConnectionVersion(), connection.getAuthorizationType());

        if (authorizationType != AuthorizationType.OAUTH2_AUTHORIZATION_CODE &&
            authorizationType != AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE) {

            return;
        }

        Map<String, Object> callbackParameters = new HashMap<>(
            oAuth2Service.checkPredefinedParameters(connection.getComponentName(), connection.getParameters()));
        OAuth2AuthorizationContext authorizationContext = unsealAuthorizationContext(connection);

        if (authorizationContext == null && authorizationType == AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE &&
            !(callbackParameters.get(Authorization.CODE_VERIFIER) instanceof String codeVerifier &&
                !codeVerifier.isBlank())) {

            throw new ConfigurationException(
                "The sign-in response is missing its authorization context, so the sign-in can't be completed. " +
                    "Start the sign-in again from the same page; if this keeps happening, the page or the embedded " +
                    "SDK that started it is out of date.",
                OAuth2ErrorType.AUTHORIZATION_CONTEXT_MISSING);
        }

        if (authorizationContext != null) {
            callbackParameters.put(Authorization.CODE_VERIFIER, authorizationContext.codeVerifier());

            if (authorizationContext.isDiscovery()) {
                if (connection.getType() == PlatformType.EMBEDDED) {
                    throw new ConfigurationException(
                        "Automatic OAuth2 discovery isn't available for embedded integrations yet. Use OAuth2 " +
                            "(PKCE) with the server's Authorization URL and Token URL, or OAuth2 (manual).",
                        OAuth2ErrorType.DISCOVERY_NOT_AVAILABLE);
                }

                validateDiscoveryResource(connection, authorizationContext);
                validateIssuer(connection, authorizationContext);

                Map<String, Object> discoveryParameters = authorizationContext.toConnectionParameters();

                removeParametersNotSuppliedByDiscovery(callbackParameters, discoveryParameters);

                callbackParameters.putAll(discoveryParameters);
            }
        }

        AuthorizationCallbackResponse authorizationCallbackResponse = Objects.requireNonNull(
            connectionDefinitionService.executeAuthorizationCallback(
                connection.getComponentName(), connection.getConnectionVersion(), connection.getAuthorizationType(),
                callbackParameters, oAuth2Service.getRedirectUri()),
            "Authorization callback returned no response for component " + connection.getComponentName());

        if (authorizationContext != null && authorizationContext.isDiscovery()) {
            Map<String, Object> discoveryParameters = authorizationContext.toConnectionParameters();
            Map<String, Object> connectionParameters = new HashMap<>(connection.getParameters());

            removeParametersNotSuppliedByDiscovery(connectionParameters, discoveryParameters);

            connectionParameters.putAll(discoveryParameters);

            connection.setParameters(connectionParameters);
        }

        connection.putAllParameters(authorizationCallbackResponse.result());

        removeParameter(connection, ISSUER_PARAMETER_NAME);

        Map<String, ?> parameters = connection.getParameters();

        Object clientId = parameters.get(CLIENT_ID);
        Object clientSecret = parameters.get(CLIENT_SECRET);
        Object predefinedClientId = callbackParameters.get(CLIENT_ID);
        Object predefinedClientSecret = callbackParameters.get(CLIENT_SECRET);

        if ((clientId == null || clientId.equals("")) && (clientSecret == null || clientSecret.equals("")) &&
            predefinedClientId != null && predefinedClientSecret != null) {

            Map<String, Object> predefinedAppParameters = new HashMap<>(
                Map.of(CLIENT_ID, predefinedClientId, CLIENT_SECRET, predefinedClientSecret));

            for (String endpointParameterName : List.of(Authorization.AUTHORIZATION_URL, Authorization.TOKEN_URL)) {
                Object endpoint = callbackParameters.get(endpointParameterName);

                if (endpoint != null) {
                    predefinedAppParameters.put(endpointParameterName, endpoint);
                }
            }

            connection.putAllParameters(predefinedAppParameters);
        }

        if (log.isWarnEnabled() && !connection.containsParameter(Authorization.REFRESH_TOKEN)) {
            log.warn(
                "OAuth2 authorization code connection for component {} does not contain refresh token",
                connection.getComponentName());
        }
    }

    private static void removeParametersNotSuppliedByDiscovery(
        Map<String, Object> parameters, Map<String, Object> discoveryParameters) {

        DISCOVERY_PARAMETER_NAMES.stream()
            .filter(parameterName -> !discoveryParameters.containsKey(parameterName))
            .forEach(parameters::remove);
    }

    private OAuth2AuthorizationContext unsealAuthorizationContext(Connection connection) {
        Map<String, ?> parameters = connection.getParameters();

        Object sealedAuthorizationContext = parameters.get(Authorization.AUTHORIZATION_CONTEXT);

        if (!(sealedAuthorizationContext instanceof String sealed) || sealed.isBlank()) {
            return null;
        }

        return oAuth2AuthorizationContextService.unseal(
            sealed, connection.getComponentName(), connection.getConnectionVersion());
    }

    private void validateDiscoveryResource(Connection connection, OAuth2AuthorizationContext authorizationContext) {
        Optional<String> protectedResourceUrlOptional = connectionDefinitionService.getProtectedResourceUrl(
            connection.getComponentName(), connection.getConnectionVersion(), connection.getAuthorizationType(),
            connection.getParameters());

        String resource = authorizationContext.resource();

        if (protectedResourceUrlOptional.isEmpty() || resource == null) {
            throw new ConfigurationException(
                "This sign-in was started for another server; try again",
                OAuth2ErrorType.INVALID_AUTHORIZATION_CONTEXT);
        }

        String sealedOrigin = originOf(resource);
        String currentOrigin = originOf(protectedResourceUrlOptional.get());

        if (sealedOrigin == null || currentOrigin == null) {
            throw new ConfigurationException(
                "This sign-in was started for another server; try again",
                OAuth2ErrorType.INVALID_AUTHORIZATION_CONTEXT);
        }

        if (!sealedOrigin.equals(currentOrigin)) {
            throw new ConfigurationException(
                "The server URL changed after this sign-in started. Start the sign-in again with the current " +
                    "server URL.",
                OAuth2ErrorType.INVALID_AUTHORIZATION_CONTEXT);
        }
    }

    private static void validateIssuer(Connection connection, OAuth2AuthorizationContext authorizationContext) {
        Map<String, ?> parameters = connection.getParameters();

        if (!(parameters.get(ISSUER_PARAMETER_NAME) instanceof String issuer) || issuer.isBlank()) {
            if (authorizationContext.issParameterRequired()) {
                throw new ConfigurationException(
                    "The sign-in response did not say which authorization server sent it; try again",
                    OAuth2ErrorType.INVALID_AUTHORIZATION_CONTEXT);
            }

            return;
        }

        String expectedIssuer = authorizationContext.issuer();

        if (expectedIssuer == null || !Objects.equals(stripTrailingSlash(issuer), stripTrailingSlash(expectedIssuer))) {
            throw new ConfigurationException(
                "The sign-in response came from an unexpected authorization server; try again",
                OAuth2ErrorType.INVALID_AUTHORIZATION_CONTEXT);
        }
    }

    private static @Nullable String originOf(String url) {
        URI uri;

        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }

        String scheme = uri.getScheme();
        String host = uri.getHost();

        if (scheme == null || host == null) {
            return null;
        }

        int port = uri.getPort();

        String origin = scheme.toLowerCase(Locale.ROOT) + "://" + host.toLowerCase(Locale.ROOT);

        return port == -1 ? origin : origin + ":" + port;
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static void removeParameter(Connection connection, String parameterName) {
        if (!connection.containsParameter(parameterName)) {
            return;
        }

        Map<String, Object> parameters = new HashMap<>(connection.getParameters());

        parameters.remove(parameterName);

        connection.setParameters(parameters);
    }

    private static void removeTransientOAuth2Parameters(Connection connection) {
        Map<String, Object> parameters = new HashMap<>(connection.getParameters());

        parameters.remove("state");
        parameters.remove(Authorization.CODE);
        parameters.remove(Authorization.CODE_VERIFIER);
        parameters.remove(Authorization.AUTHORIZATION_CONTEXT);

        connection.setParameters(parameters);
    }

    @Override
    public Integer executeConnectionRefresh(Long connectionId) {
        Connection connection = connectionService.getConnection(connectionId);

        ComponentConnection componentConnection = new ComponentConnection(
            connection.getComponentName(), connection.getConnectionVersion(), connection.getId(),
            connection.getParameters(), connection.getAuthorizationType());

        connectionDefinitionService.executeConnectionRefresh(componentConnection);

        connection = connectionService.getConnection(connectionId);

        Map<String, ?> parameters = connection.getParameters();

        log.info("Executed connection refresh for connection with connectionId: {}", connectionId);

        return (Integer) parameters.get("expires_in");
    }

    @Override
    @Transactional(readOnly = true)
    public ConnectionDTO getConnection(Long id) {
        Connection connection = connectionService.getConnection(id);

        return toConnectionDTO(
            isConnectionUsed(Validate.notNull(connection.getId(), "id"), connection.getType()),
            connection, tagService.getTags(connection.getTagIds()));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isConnectionUsed(long id) {
        Connection connection = connectionService.getConnection(id);

        return isConnectionUsed(id, connection.getType());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectionDTO> getConnections(List<Long> connectionIds, PlatformType type) {
        return connectionService.getConnections(connectionIds)
            .stream()
            .map(connection -> toConnectionDTO(
                isConnectionUsed(Validate.notNull(connection.getId(), "id"), type), connection, List.of()))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectionDTO> getConnections(
        String componentName, Integer connectionVersion, List<Long> connectionIds, Long tagId, Long environmentId,
        PlatformType type) {

        List<Connection> connections = CollectionUtils.filter(
            connectionService.getConnections(
                componentName, connectionVersion, tagId, environmentId, type),
            connection -> connectionIds.isEmpty() || connectionIds.contains(connection.getId()));

        return getConnections(connections);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tag> getConnectionTags(PlatformType type) {
        List<Connection> connections = connectionService.getConnections(type);

        return tagService.getTags(
            connections
                .stream()
                .map(Connection::getTagIds)
                .flatMap(Collection::stream)
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, ?> getReauthorizationParameters(long id, String componentName, int connectionVersion) {
        Connection connection = connectionService.getConnection(id);

        validateOwnerOrAdmin(connection);

        if (!Objects.equals(connection.getComponentName(), componentName) ||
            connection.getConnectionVersion() != connectionVersion) {

            throw new ConfigurationException(
                "Connection id=%s does not belong to component %s version %s".formatted(
                    id, componentName, connectionVersion),
                ConnectionErrorType.INVALID_CONNECTION_COMPONENT_NAME);
        }

        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionConnectionDefinition(
            componentName, connectionVersion);

        List<String> authorizationPropertyNames = getAuthorizationPropertyNames(connectionDefinition);

        List<? extends BaseProperty> connectionProperties = connectionDefinition.getProperties();

        List<String> connectionPropertyNames = connectionProperties.stream()
            .map(BaseProperty::getName)
            .filter(propertyName -> !authorizationPropertyNames.contains(propertyName))
            .toList();

        return getConnectionParameters(connection.getParameters(), connectionPropertyNames);
    }

    @Override
    public void update(long id, List<Tag> tags) {
        validateOwnerOrAdmin(connectionService.getConnection(id));

        tags = checkTags(tags);

        connectionService.update(id, CollectionUtils.map(tags, Tag::getId));
    }

    @Override
    public void update(long id, String name, List<Tag> tags, int version) {
        validateOwnerOrAdmin(connectionService.getConnection(id));

        tags = checkTags(tags);

        connectionService.update(id, name, CollectionUtils.map(tags, Tag::getId), version);
    }

    @Override
    public void update(long id, String name, Map<String, ?> connectionParameters, List<Tag> tags, int version) {
        Connection connection = connectionService.getConnection(id);

        validateOwnerOrAdmin(connection);

        tags = checkTags(tags);

        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionConnectionDefinition(
            connection.getComponentName(), connection.getConnectionVersion());

        List<String> connectionPropertyNames = CollectionUtils.stream(connectionDefinition.getProperties())
            .map(BaseProperty::getName)
            .toList();

        Map<String, Object> replacedParameters = new HashMap<>(connection.getParameters());

        connectionPropertyNames.forEach(replacedParameters::remove);

        for (String connectionPropertyName : connectionPropertyNames) {
            Object value = connectionParameters.get(connectionPropertyName);

            if (value != null && !"".equals(value)) {
                replacedParameters.put(connectionPropertyName, value);
            }
        }

        connectionService.update(id, name, CollectionUtils.map(tags, Tag::getId), replacedParameters, version);
    }

    private boolean isConnectedUserOwned(Connection connection) {
        if (connection.getType() != PlatformType.EMBEDDED) {
            return false;
        }

        ConnectionOwnershipExemption connectionOwnershipExemption =
            connectionOwnershipExemptionProvider.getIfAvailable();

        return connectionOwnershipExemption != null &&
            connectionOwnershipExemption.isConnectedUserOwned(Validate.notNull(connection.getId(), "id"));
    }

    private void validateOwnerOrAdmin(Connection connection) {
        if (!SecurityUtils.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required to modify connection " + connection.getId());
        }

        if (isConnectedUserOwned(connection)) {
            return;
        }

        String currentUserLogin = SecurityUtils.getCurrentUserLogin();

        if (!currentUserLogin.equals(connection.getCreatedBy()) &&
            !SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {

            throw new AccessDeniedException(
                "Only the connection creator or an admin can modify connection " + connection.getId());
        }
    }

    private void validateSecretOwner(Connection connection) {
        if (!SecurityUtils.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication required to replace the credentials of connection " + connection.getId());
        }

        if (isConnectedUserOwned(connection)) {
            ConnectionOwnershipExemption connectionOwnershipExemption =
                connectionOwnershipExemptionProvider.getObject();

            if (connectionOwnershipExemption.isOwnedByCurrentConnectedUser(
                Validate.notNull(connection.getId(), "id"))) {

                return;
            }

            throw new AccessDeniedException(
                "Only the owning connected user can replace the credentials of connection " + connection.getId());
        }

        if (!ConnectionSecrets.canCurrentUserReplaceSecrets(connection.getCreatedBy())) {
            throw new AccessDeniedException(
                "Only the connection owner or a tenant admin can replace the credentials of connection " +
                    connection.getId());
        }
    }

    private List<Tag> checkTags(List<Tag> tags) {
        return CollectionUtils.isEmpty(tags) ? Collections.emptyList() : tagService.save(tags);
    }

    private static boolean containsTag(Connection connection, Tag tag) {
        List<Long> curTagIds = connection.getTagIds();

        return curTagIds.contains(tag.getId());
    }

    private boolean isConnectionUsed(long connectionId, PlatformType type) {
        return isUsedByWorkflows(connectionId, type) || !describeUsages(connectionId).isEmpty();
    }

    private boolean isUsedByWorkflows(long connectionId, PlatformType type) {
        boolean connectionUsed;

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(type);

        connectionUsed = jobPrincipalAccessor.isConnectionUsed(connectionId);

        if (!connectionUsed) {
            connectionUsed = workflowTestConfigurationService.isConnectionUsed(connectionId);
        }

        return connectionUsed;
    }

    private List<String> describeUsages(long connectionId) {
        return connectionUsageCheckers.stream()
            .flatMap(connectionUsageChecker -> connectionUsageChecker.describeUsages(connectionId)
                .stream())
            .toList();
    }

    private List<Tag> filterTags(List<Tag> tags, Connection connection) {
        return tags
            .stream()
            .filter(tag -> containsTag(connection, tag))
            .toList();
    }

    private static List<String> getAuthorizationPropertyNames(ConnectionDefinition connectionDefinition) {
        List<com.bytechef.platform.component.domain.Authorization> authorizations =
            connectionDefinition.getAuthorizations();

        return authorizations.stream()
            .flatMap(authorization -> CollectionUtils.stream(authorization.getProperties()))
            .map(BaseProperty::getName)
            .toList();
    }

    private static Map<String, ?> getAuthorizationParameters(
        Map<String, ?> parameters, List<String> authorizationPropertyNames) {

        return parameters.entrySet()
            .stream()
            .filter(entry -> authorizationPropertyNames.contains(entry.getKey()))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectionDTO> toConnectionDTOs(List<Connection> connections) {
        return getConnections(connections);
    }

    private List<ConnectionDTO> getConnections(List<Connection> connections) {
        List<Tag> tags = tagService.getTags(
            connections
                .stream()
                .flatMap(connection -> CollectionUtils.stream(connection.getTagIds()))
                .filter(Objects::nonNull)
                .toList());

        return connections.stream()
            .map(connection -> {
                Long connectionId = connection.getId();

                try {
                    return toConnectionDTO(
                        isConnectionUsed(Validate.notNull(connectionId, "id"), connection.getType()), connection,
                        filterTags(tags, connection));
                } catch (IllegalStateException | IllegalArgumentException | NoSuchElementException exception) {
                    if (log.isDebugEnabled()) {
                        log.debug(
                            "Failed to build ConnectionDTO for connection id={} componentName={}; "
                                + "returning a degraded placeholder so admins can see the row exists",
                            connectionId, connection.getComponentName(), exception);
                    } else {
                        log.warn(
                            "Failed to build ConnectionDTO for connection id={} componentName={}; "
                                + "returning a degraded placeholder so admins can see the row exists",
                            connectionId, connection.getComponentName());
                    }

                    if (meterRegistry != null) {
                        Counter.builder("bytechef_connection_list_dto_failed")
                            .description("Number of connections returned as degraded placeholders from list "
                                + "responses due to DTO mapping errors")
                            .tag("componentName", String.valueOf(connection.getComponentName()))
                            .register(meterRegistry)
                            .increment();
                    }

                    return buildDegradedConnectionDTO(connection, filterTags(tags, connection), exception);
                }
            })
            .toList();
    }

    private static ConnectionDTO buildDegradedConnectionDTO(Connection connection, List<Tag> tags, Throwable cause) {
        return ConnectionDTO.builder()
            .active(false)
            .authorizationType(null)
            .baseUri(null)
            .componentName(connection.getComponentName())
            .connectionVersion(connection.getConnectionVersion())
            .createdBy(connection.getCreatedBy())
            .createdDate(connection.getCreatedDate())
            .credentialStatus(connection.getCredentialStatus())
            .environmentId(connection.getEnvironmentId())
            .id(connection.getId())
            .lastModifiedBy(connection.getLastModifiedBy())
            .lastModifiedDate(connection.getLastModifiedDate())
            .name(degradedName(connection, cause))
            .status(connection.getStatus())
            .tags(tags)
            .version(connection.getVersion())
            .visibility(connection.getVisibility())
            .build();
    }

    private static String degradedName(Connection connection, Throwable cause) {
        Class<? extends Throwable> causeClass = cause.getClass();

        String suffix = " [unavailable: " + causeClass.getSimpleName() + "]";
        String name = connection.getName();

        return name == null ? suffix.trim() : name + suffix;
    }

    private static Map<String, ?> getConnectionParameters(
        Map<String, ?> parameters, List<String> connectionPropertyNames) {

        return parameters.entrySet()
            .stream()
            .filter(entry -> connectionPropertyNames.contains(entry.getKey()))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private ConnectionDTO toConnectionDTO(boolean active, Connection connection, List<Tag> tags) {
        Map<String, ?> parameters = connection.getParameters();
        String componentName = connection.getComponentName();
        int connectionVersion = connection.getConnectionVersion();

        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionConnectionDefinition(
            componentName, connectionVersion);

        List<String> authorizationPropertyNames = getAuthorizationPropertyNames(connectionDefinition);
        List<String> connectionPropertyNames = connectionDefinition.getProperties()
            .stream()
            .map(BaseProperty::getName)
            .toList();
        Map<String, ?> predefinedParameters = oAuth2Service.checkPredefinedParameters(componentName, parameters);
        String baseUri = getBaseUri(connection, componentName, connectionVersion, parameters);

        return new ConnectionDTO(
            active, getAuthorizationParameters(predefinedParameters, authorizationPropertyNames), baseUri, connection,
            getConnectionParameters(parameters, connectionPropertyNames), tags);
    }

    private String getBaseUri(
        Connection connection, String componentName, int connectionVersion, Map<String, ?> parameters) {

        String uri = null;

        try {
            ComponentConnection componentConnection = new ComponentConnection(
                componentName, connectionVersion, connection.getId(), parameters,
                connection.getAuthorizationType());

            uri = connectionDefinitionService.executeBaseUri(componentName, componentConnection)
                .orElse(null);
        } catch (Exception exception) {
            log.warn(
                "Failed to compute baseUri for connection id={} componentName={}; returning null",
                connection.getId(), componentName, exception);
        }

        return uri;
    }
}
