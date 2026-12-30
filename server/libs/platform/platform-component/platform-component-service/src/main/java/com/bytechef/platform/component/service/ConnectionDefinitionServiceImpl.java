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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.Authorization.CODE;
import static com.bytechef.component.definition.ConnectionDefinition.BaseUriFunction;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.ErrorResponseUtils;
import com.bytechef.commons.util.FormatUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.ApiTokenLocation;
import com.bytechef.component.definition.Authorization.ApplyFunction;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationCallbackFunction;
import com.bytechef.component.definition.Authorization.AuthorizationCallbackResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.Authorization.AuthorizationUrlFunction;
import com.bytechef.component.definition.Authorization.ClientIdFunction;
import com.bytechef.component.definition.Authorization.ClientSecretFunction;
import com.bytechef.component.definition.Authorization.OAuth2AuthorizationExtraQueryParametersFunction;
import com.bytechef.component.definition.Authorization.PkceFunction;
import com.bytechef.component.definition.Authorization.ProtectedResourceUrlFunction;
import com.bytechef.component.definition.Authorization.RefreshFunction;
import com.bytechef.component.definition.Authorization.RefreshTokenFunction;
import com.bytechef.component.definition.Authorization.RefreshTokenResponse;
import com.bytechef.component.definition.Authorization.RefreshUrlFunction;
import com.bytechef.component.definition.Authorization.ScopesFunction;
import com.bytechef.component.definition.Authorization.TokenUrlFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.annotation.WithTokenRefresh;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ComponentNameParam;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ConnectionParam;
import com.bytechef.platform.component.aspect.TokenRefreshHandler;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ScriptComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.OAuth2AuthorizationParameters;
import com.bytechef.platform.component.exception.ConnectionDefinitionErrorType;
import com.bytechef.platform.component.util.OAuth2DiscoveryUtils;
import com.bytechef.platform.oauth2.domain.DiscoveredAuthorizationServer;
import com.bytechef.platform.oauth2.domain.OAuth2AuthorizationContext;
import com.bytechef.platform.oauth2.domain.RegisteredClient;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import com.bytechef.platform.oauth2.service.OAuth2AuthorizationContextService;
import com.bytechef.platform.oauth2.service.OAuth2DiscoveryService;
import com.github.mizosoft.methanol.FormBodyPublisher;
import com.github.mizosoft.methanol.Methanol;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@Service("connectionDefinitionService")
public class ConnectionDefinitionServiceImpl implements ConnectionDefinitionService {

    private static final Logger log = LoggerFactory.getLogger(ConnectionDefinitionServiceImpl.class);
    private static final String HTTP_ALLOWED_HOSTS_HINT =
        ". If this is a trusted internal server, an administrator can add its host to the " +
            "bytechef.component.http.allowed-private-hosts setting (BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS).";
    private static final String OAUTH2_ALLOWED_HOSTS_HINT =
        ". If this is a trusted internal server, an administrator can add its host to the " +
            "bytechef.oauth2.discovery.allowed-private-hosts setting (BYTECHEF_OAUTH2_DISCOVERY_ALLOWED_PRIVATE_HOSTS).";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final ContextFactory contextFactory;
    private final Set<String> httpAllowedHosts;
    private final ObjectProvider<OAuth2AuthorizationContextService> oAuth2AuthorizationContextServiceProvider;
    private final ObjectProvider<OAuth2DiscoveryService> oAuth2DiscoveryServiceProvider;
    private final Set<String> oAuth2AllowedHosts;
    private final TokenRefreshHandler tokenRefreshHandler;

    public ConnectionDefinitionServiceImpl(
        ApplicationProperties applicationProperties, @Lazy ComponentDefinitionRegistry componentDefinitionRegistry,
        ContextFactory contextFactory, @Lazy TokenRefreshHandler tokenRefreshHandler,
        ObjectProvider<OAuth2DiscoveryService> oAuth2DiscoveryServiceProvider,
        ObjectProvider<OAuth2AuthorizationContextService> oAuth2AuthorizationContextServiceProvider) {

        ApplicationProperties.Component component = applicationProperties.getComponent();

        ApplicationProperties.Component.Http http = component.getHttp();

        ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

        ApplicationProperties.Oauth2.Discovery discovery = oauth2.getDiscovery();

        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.contextFactory = contextFactory;
        this.httpAllowedHosts = Set.copyOf(http.getAllowedPrivateHosts());
        this.oAuth2AuthorizationContextServiceProvider = oAuth2AuthorizationContextServiceProvider;
        this.oAuth2DiscoveryServiceProvider = oAuth2DiscoveryServiceProvider;
        this.oAuth2AllowedHosts = Set.copyOf(discovery.getAllowedPrivateHosts());
        this.tokenRefreshHandler = tokenRefreshHandler;
    }

    @Override
    public Map<String, ?> executeAcquire(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters, Context context) {

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        try {
            return authorization.getAcquire()
                .orElseThrow(() -> new IllegalStateException("Acquire function is not defined."))
                .apply(ParametersFactory.create(connectionParameters), context);
        } catch (Exception e) {
            throw new ConfigurationException(e, ConnectionDefinitionErrorType.ACQUIRE_FAILED);
        }
    }

    @Override
    public ApplyResponse executeAuthorizationApply(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters, Context context) {

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        ApplyFunction applyFunction = authorization.getApply()
            .orElse(getDefaultApplyFunction(authorization.getType()));

        try {
            return applyFunction.apply(ParametersFactory.create(connectionParameters), context);
        } catch (Exception e) {
            throw new ConfigurationException(e, ConnectionDefinitionErrorType.AUTHORIZATION_APPLY_FAILED);
        }
    }

    @Override
    public AuthorizationCallbackResponse executeAuthorizationCallback(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters, String redirectUri) {

        return executeAuthorizationCallback(
            componentName, connectionVersion, authorizationType, connectionParameters,
            contextFactory.createContext(componentName, null), redirectUri);
    }

    @Override
    public Optional<String> executeBaseUri(
        String componentName, ComponentConnection componentConnection, Context context) {

        return executeBaseUriInternal(componentName, componentConnection, context);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ConnectionDefinitionErrorType.class,
        errorTypeField = "INVALID_CLAIM")
    public Optional<String> executeBaseUri(
        @ComponentNameParam String componentName, @ConnectionParam ComponentConnection componentConnection) {
        Context context = contextFactory.createContext(componentName, componentConnection);

        return executeBaseUriInternal(componentName, componentConnection, context);
    }

    @Override
    public ProviderException executeProcessErrorResponse(
        String componentName, int componentVersion, int connectionVersion, @Nullable String componentOperationName,
        int statusCode, Object body, Map<String, List<String>> headers) {

        com.bytechef.component.definition.ConnectionDefinition connectionDefinition =
            componentDefinitionRegistry.getConnectionDefinition(componentName, connectionVersion);

        Context context = contextFactory.createContext(componentName, null);

        try {
            return connectionDefinition.getProcessErrorResponse()
                .orElseGet(() -> (statusCode1, body1, headers1, context1) -> ProviderException.getProviderException(
                    statusCode1, body1))
                .apply(statusCode, body, headers, context);
        } catch (Exception e) {
            throw new ExecutionException(e, ConnectionDefinitionErrorType.INVALID_CLAIM);
        }
    }

    @Override
    public ComponentConnection executeConnectionRefresh(ComponentConnection componentConnection) {
        Context context = contextFactory.createContext(
            componentConnection.getComponentName(), componentConnection);

        return tokenRefreshHandler.refreshCredentials(componentConnection, context);
    }

    @Override
    public RefreshTokenResponse executeRefresh(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters, Context context) {

        if (log.isTraceEnabled()) {
            log.trace("Executing with {} authorization type.", authorizationType);
        }

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        if (log.isTraceEnabled()) {
            log.trace("Executing with persisted refresh token {}", authorization.getRefreshToken());
        }

        RefreshUrlFunction refreshUrlFunction = authorization.getRefreshUrl()
            .orElse(
                (connectionParameters1, context1) -> getDefaultRefreshUrl(
                    connectionParameters1,
                    authorization.getTokenUrl()
                        .orElse((connectionParameters2, context2) -> getDefaultTokenUrl(connectionParameters2)),
                    context1));

        refreshUrlFunction = validatingRefreshUrlFunction(refreshUrlFunction, usesDiscovery(authorization));

        RefreshFunction refreshFunction = authorization.getRefresh()
            .orElse(
                getDefaultRefreshFunction(
                    authorization.getClientId()
                        .orElse((connectionParameters1, context1) -> getDefaultClientId(connectionParameters1)),
                    authorization.getClientSecret()
                        .orElse((connectionParameters1, context1) -> getDefaultClientSecret(connectionParameters1)),
                    authorization.getRefreshToken()
                        .orElse((connectionParameters1, context1) -> getDefaultRefreshToken(connectionParameters1)),
                    refreshUrlFunction));

        try {
            if (log.isTraceEnabled()) {
                log.trace("Refreshing using {}", FormatUtils.toString(connectionParameters));
            }

            return refreshFunction.apply(ParametersFactory.create(connectionParameters), context);

        } catch (Exception exception) {
            String message = "Unable to perform oauth token refresh";

            if (exception instanceof ConfigurationException configurationException &&
                configurationException.getEntityClass() == OAuth2ErrorType.class) {

                message = message + ": " + configurationException.getMessage();
            }

            throw new ConfigurationException(
                message, exception, ConnectionDefinitionErrorType.OAUTH_TOKEN_REFRESH_FAILED);
        }
    }

    @Override
    public List<String> getAuthorizationDetectOn(
        String componentName, int connectionVersion, AuthorizationType authorizationType) {

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        return authorization.getDetectOn();
    }

    @Override
    public List<Object> getAuthorizationRefreshOn(
        String componentName, int connectionVersion, AuthorizationType authorizationType) {

        Optional<Authorization> authorizationOptional = componentDefinitionRegistry.fetchAuthorization(
            componentName, connectionVersion, authorizationType);

        if (authorizationOptional.isEmpty()) {
            log.warn(
                "Authorization not found for component '{}', version {}, type '{}'", componentName, connectionVersion,
                authorizationType);

            return List.of();
        }

        Authorization authorization = authorizationOptional.get();

        if (!isOAuth2AuthorizationCode(authorizationType) && authorization.getAcquire()
            .isEmpty()) {

            return List.of();
        }

        return authorization.getRefreshOn();
    }

    @Override
    public AuthorizationType getAuthorizationType(
        String componentName, int connectionVersion, AuthorizationType authorizationType) {

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        return authorization.getType();
    }

    @Override
    public ConnectionDefinition getConnectionConnectionDefinition(String componentName, int connectionVersion) {
        return toConnectionDefinition(
            componentDefinitionRegistry.getComponentDefinitions(componentName)
                .stream()
                .filter(componentDefinition -> componentDefinition.getConnection()
                    .isPresent())
                .filter(componentDefinition -> {
                    com.bytechef.component.definition.ConnectionDefinition connectionDefinition =
                        componentDefinition.getConnection()
                            .orElseThrow();

                    return connectionDefinition.getVersion() == connectionVersion;
                })
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    String.format(
                        "Could not find connection definition for component=%s, version=%d", componentName,
                        connectionVersion))));
    }

    @Override
    public Optional<String> getProtectedResourceUrl(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters) {

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        Optional<ProtectedResourceUrlFunction> protectedResourceUrlFunctionOptional =
            authorization.getProtectedResourceUrl();

        if (protectedResourceUrlFunctionOptional.isEmpty()) {
            return Optional.empty();
        }

        ProtectedResourceUrlFunction protectedResourceUrlFunction = protectedResourceUrlFunctionOptional.get();

        try {
            return Optional.ofNullable(
                protectedResourceUrlFunction.apply(
                    ParametersFactory.create(connectionParameters),
                    contextFactory.createContext(componentName, null)));
        } catch (Exception exception) {
            throw new ConfigurationException(
                exception, ConnectionDefinitionErrorType.INVALID_OAUTH2_AUTHORIZATION_PARAMETERS);
        }
    }

    @Override
    public ConnectionDefinition getConnectionDefinition(String componentName, Integer componentVersion) {
        return toConnectionDefinition(
            componentDefinitionRegistry.getComponentDefinition(componentName, componentVersion));
    }

    @Override
    public List<ConnectionDefinition> getConnectionDefinitions() {
        return componentDefinitionRegistry.getComponentDefinitions()
            .stream()
            .filter(componentDefinition -> componentDefinition.getConnection()
                .isPresent())
            .map(ConnectionDefinitionServiceImpl::toConnectionDefinition)
            .toList();
    }

    @Override
    public List<ConnectionDefinition> getConnectionDefinitions(
        String componentName, Integer componentVersion) {

        return getConnectableComponentDefinitions(componentName, componentVersion)
            .stream()
            .map(ConnectionDefinitionServiceImpl::toConnectionDefinition)
            .toList();
    }

    public OAuth2AuthorizationParameters getOAuth2AuthorizationParameters(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters) {

        return getOAuth2AuthorizationParameters(
            componentName, connectionVersion, authorizationType, connectionParameters,
            contextFactory.createContext(componentName, null));
    }

    private AuthorizationCallbackResponse executeAuthorizationCallback(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters, Context context, String redirectUri) {

        if (log.isTraceEnabled()) {
            log.trace("Executing with {} authorization type.", authorizationType);
        }

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        String verifier = MapUtils.getString(connectionParameters, Authorization.CODE_VERIFIER);

        TokenUrlFunction tokenUrlFunction = authorization.getTokenUrl()
            .orElse((connectionParameters1, context1) -> getDefaultTokenUrl(connectionParameters1));

        tokenUrlFunction = validatingTokenUrlFunction(tokenUrlFunction, usesDiscovery(authorization));

        AuthorizationCallbackFunction authorizationCallbackFunction = authorization.getAuthorizationCallback()
            .orElse(
                getDefaultAuthorizationCallbackFunction(
                    authorization.getClientId()
                        .orElse((connectionParameters1, context1) -> getDefaultClientId(connectionParameters1)),
                    authorization.getClientSecret()
                        .orElse((connectionParameters1, context1) -> getDefaultClientSecret(connectionParameters1)),
                    tokenUrlFunction));

        try {
            return authorizationCallbackFunction.apply(
                ParametersFactory.create(connectionParameters),
                MapUtils.getString(connectionParameters, CODE), redirectUri, verifier, context);
        } catch (Exception e) {
            throw new ConfigurationException(
                e, ConnectionDefinitionErrorType.AUTHORIZATION_CALLBACK_FAILED);
        }
    }

    private Optional<String> executeBaseUriInternal(
        String componentName, ComponentConnection componentConnection, Context context) {

        com.bytechef.component.definition.ConnectionDefinition connectionDefinition =
            componentDefinitionRegistry.getConnectionDefinition(componentName, componentConnection.getVersion());

        BaseUriFunction baseUriFunction = connectionDefinition.getBaseUri()
            .orElse((connectionParameters, context1) -> getDefaultBaseUri(connectionParameters));

        return Optional.ofNullable(
            baseUriFunction.apply(ParametersFactory.create(componentConnection.parameters()), context));
    }

    private List<ComponentDefinition> getConnectableComponentDefinitions(
        String componentName, Integer componentVersion) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        if (componentDefinition instanceof ScriptComponentDefinition) {
            return componentDefinitionRegistry.getComponentDefinitions()
                .stream()
                .filter(curComponentDefinition -> curComponentDefinition.getConnection()
                    .isPresent())
                .toList();
        } else {
            return List.of(componentDefinition);
        }
    }

    private static ApplyFunction getDefaultApplyFunction(AuthorizationType type) {
        if (log.isTraceEnabled()) {
            log.trace("Resolving applyFunction for {} authorization type.", type);
        }

        return switch (type) {
            case API_KEY -> (Parameters connectionParameters, Context context) -> {
                String addTo = MapUtils.getString(
                    connectionParameters, Authorization.ADD_TO, ApiTokenLocation.HEADER.name());

                if (ApiTokenLocation.valueOf(addTo.toUpperCase()) == ApiTokenLocation.HEADER) {
                    return ApplyResponse.ofHeaders(
                        Map.of(
                            MapUtils.getString(connectionParameters, Authorization.KEY, Authorization.API_TOKEN),
                            List.of(MapUtils.getString(connectionParameters, Authorization.VALUE, ""))));
                } else {
                    return ApplyResponse.ofQueryParameters(
                        Map.of(
                            MapUtils.getString(connectionParameters, Authorization.KEY, Authorization.API_TOKEN),
                            List.of(MapUtils.getString(connectionParameters, Authorization.VALUE, ""))));
                }
            };
            case BASIC_AUTH, DIGEST_AUTH -> (Parameters connectionParameters, Context context) -> {
                String valueToEncode =
                    MapUtils.getString(connectionParameters, Authorization.USERNAME, "") +
                        ":" + MapUtils.getString(connectionParameters, Authorization.PASSWORD, "");

                return ApplyResponse.ofHeaders(
                    Map.of(
                        "Authorization",
                        List.of(
                            "Basic " +
                                EncodingUtils.base64EncodeToString(valueToEncode.getBytes(StandardCharsets.UTF_8)))));
            };
            case BEARER_TOKEN -> (Parameters connectionParameters, Context context) -> ApplyResponse.ofHeaders(
                Map.of(
                    Authorization.AUTHORIZATION,
                    List.of(
                        Authorization.BEARER + " " + MapUtils.getString(connectionParameters, Authorization.TOKEN))));
            case CUSTOM -> (Parameters connectionParameters, Context context) -> null;
            case OAUTH2_CLIENT_CREDENTIALS -> getDefaultOAuth2ClientCredentialsApplyFunction();
            case OAUTH2_AUTHORIZATION_CODE, OAUTH2_AUTHORIZATION_CODE_PKCE,
                OAUTH2_IMPLICIT_CODE, OAUTH2_RESOURCE_OWNER_PASSWORD -> (
                    Parameters connectionParameters, Context context) -> ApplyResponse.ofHeaders(
                        Map.of(
                            Authorization.AUTHORIZATION,
                            List.of(
                                MapUtils.getString(
                                    connectionParameters, Authorization.HEADER_PREFIX,
                                    Authorization.BEARER) +
                                    " " +
                                    MapUtils.getRequiredString(connectionParameters, Authorization.ACCESS_TOKEN))));
        };
    }

    private static ApplyFunction getDefaultOAuth2ClientCredentialsApplyFunction() {
        return (Parameters connectionParameters, Context context) -> {
            Map<String, String> formParameters = new LinkedHashMap<>();

            formParameters.put("grant_type", "client_credentials");

            String scopes = MapUtils.getString(connectionParameters, Authorization.SCOPES);

            if (scopes != null && !scopes.isBlank()) {
                scopes = scopes.replace(",", " ");

                formParameters.put("scope", scopes.trim());
            }

            String base64Credentials = context.encoder(
                encoder -> encoder.base64Encode(
                    MapUtils.getString(connectionParameters, Authorization.CLIENT_ID), ":",
                    MapUtils.getString(connectionParameters, Authorization.CLIENT_SECRET)));

            String accessToken = context.http(http -> {
                Context.Http.Response tokenResponse =
                    http.post(MapUtils.getRequiredString(connectionParameters, Authorization.TOKEN_URL))
                        .body(Context.Http.Body.of(formParameters, Context.Http.BodyContentType.FORM_URL_ENCODED))
                        .header("Authorization", "Basic " + base64Credentials)
                        .configuration(
                            Context.Http.responseType(Context.Http.ResponseType.JSON)
                                .disableAuthorization(true))
                        .execute();

                if (tokenResponse.getStatusCode() == 200) {
                    Map<String, Object> responseBody = tokenResponse.getBody(Map.class);

                    Object accessTokenObject = responseBody.get(Authorization.ACCESS_TOKEN);

                    if (accessTokenObject instanceof String accessTokenString) {
                        if (!accessTokenString.isBlank()) {
                            return accessTokenString;
                        }

                        context.log(log -> log.error("Extracted access token has no value"));

                        throw new RuntimeException("OAuth token request failed");
                    }
                }

                context.log(log -> log.error(
                    "Access token request failed with status code: {}",
                    tokenResponse.getStatusCode()));

                if (Objects.nonNull(tokenResponse.getBody())) {
                    context.log(log -> log.trace("Response body: {}", tokenResponse.getBody()));
                }

                throw new RuntimeException(
                    "OAuth provider rejected access token request with status " + tokenResponse.getStatusCode());
            });

            return ApplyResponse.ofHeaders(
                Map.of(
                    Authorization.AUTHORIZATION,
                    List.of(
                        MapUtils.getString(
                            connectionParameters, Authorization.HEADER_PREFIX,
                            Authorization.BEARER) +
                            " " + accessToken)));
        };
    }

    private static AuthorizationCallbackFunction getDefaultAuthorizationCallbackFunction(
        ClientIdFunction clientIdFunction, ClientSecretFunction clientSecretFunction,
        TokenUrlFunction tokenUrlFunction) {

        if (log.isTraceEnabled()) {
            log.trace("Executing with clientId, clientSecret, tokenUrl");
        }

        return (connectionParameters, code, redirectUri, codeVerifier, context) -> {
            FormBodyPublisher.Builder builder = FormBodyPublisher.newBuilder();

            String clientId = clientIdFunction.apply(connectionParameters, context);
            String clientSecret = clientSecretFunction.apply(connectionParameters, context);
            String tokenEndpointAuthMethod = MapUtils.getString(
                connectionParameters, Authorization.TOKEN_ENDPOINT_AUTH_METHOD,
                Authorization.TOKEN_ENDPOINT_AUTH_METHOD_POST);

            builder.query("client_id", clientId);

            if (sendsSecretInBody(clientSecret, tokenEndpointAuthMethod)) {
                builder.query("client_secret", clientSecret);
            }

            builder.query("code", code);
            builder.query("grant_type", "authorization_code");
            builder.query("redirect_uri", redirectUri);

            if (codeVerifier != null) {
                builder.query("code_verifier", codeVerifier);
            }

            addResource(builder, connectionParameters);

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .POST(builder.build())
                .uri(URI.create(tokenUrlFunction.apply(connectionParameters, context)))
                .header("Accept", "application/json");

            applyBasicAuthentication(requestBuilder, clientId, clientSecret, tokenEndpointAuthMethod);

            try (HttpClient httpClient = Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build()) {

                HttpResponse<String> httpResponse = httpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofString());

                if (httpResponse.statusCode() < 200 || httpResponse.statusCode() > 299) {
                    throw new ConfigurationException(
                        "OAuth provider rejected the authorization code exchange: " +
                            ErrorResponseUtils.describe(httpResponse.statusCode(), httpResponse.body()),
                        ConnectionDefinitionErrorType.INVALID_CLAIM);
                }

                if (httpResponse.body() == null) {
                    throw new ConfigurationException(
                        "Invalid claim", ConnectionDefinitionErrorType.INVALID_CLAIM);
                }

                return new AuthorizationCallbackResponse(JsonUtils.read(httpResponse.body(), new TypeReference<>() {}));
            }
        };
    }

    /**
     * Constructs the default refresh function for OAuth token refresh handling. This function generates a POST request
     * to the OAuth provider's token endpoint using the provided client ID, client secret, refresh token, and grant
     * type. The response is processed to retrieve the new access token, refresh token, and expiration time if
     * available. If the token refresh attempt fails, appropriate exceptions are thrown to handle errors.
     *
     * @param clientIdFunction     a function that retrieves the client ID using the connection parameters and context
     * @param clientSecretFunction a function that retrieves the client secret using the connection parameters and
     *                             context
     * @param refreshTokenFunction a function that retrieves the refresh token using the connection parameters and
     *                             context
     * @param refreshUrlFunction   a function that retrieves the refresh token URL using the connection parameters and
     *                             context
     * @return a {@code RefreshFunction} that executes the defined behavior for refreshing an OAuth token
     * @throws ConfigurationException if the token refresh attempt fails due to HTTP errors or unexpected response
     *                                content
     */
    private static RefreshFunction getDefaultRefreshFunction(
        ClientIdFunction clientIdFunction, ClientSecretFunction clientSecretFunction,
        RefreshTokenFunction refreshTokenFunction, RefreshUrlFunction refreshUrlFunction) {

        if (log.isTraceEnabled()) {
            log.trace("Default refresh function using refresh token function {}", refreshTokenFunction);
        }

        return (connectionParameters, context) -> {
            FormBodyPublisher.Builder builder = FormBodyPublisher.newBuilder();

            String clientId = clientIdFunction.apply(connectionParameters, context);
            String clientSecret = clientSecretFunction.apply(connectionParameters, context);
            String tokenEndpointAuthMethod = MapUtils.getString(
                connectionParameters, Authorization.TOKEN_ENDPOINT_AUTH_METHOD,
                Authorization.TOKEN_ENDPOINT_AUTH_METHOD_POST);

            builder.query("client_id", clientId);

            if (sendsSecretInBody(clientSecret, tokenEndpointAuthMethod)) {
                builder.query("client_secret", clientSecret);
            }

            builder.query("refresh_token", refreshTokenFunction.apply(connectionParameters, context));
            builder.query("grant_type", "refresh_token");

            addResource(builder, connectionParameters);

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .POST(builder.build())
                .uri(URI.create(refreshUrlFunction.apply(connectionParameters, context)))
                .header("Accept", "application/json");

            applyBasicAuthentication(requestBuilder, clientId, clientSecret, tokenEndpointAuthMethod);

            try (HttpClient httpClient = Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build()) {

                HttpResponse<String> httpResponse = httpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofString());

                if (httpResponse.statusCode() < 200 || httpResponse.statusCode() > 299) {
                    throw new ConfigurationException(
                        "OAuth provider rejected token refresh request: " +
                            ErrorResponseUtils.describe(httpResponse.statusCode(), httpResponse.body()),
                        ConnectionDefinitionErrorType.TOKEN_REFRESH_FAILED);
                }

                if (httpResponse.body() == null) {
                    throw new ConfigurationException(
                        "Unable to locate access_token, body content misses",
                        ConnectionDefinitionErrorType.INVALID_CLAIM);
                }

                Map<String, Object> responseMap = JsonUtils.read(httpResponse.body(), new TypeReference<>() {});

                return new RefreshTokenResponse(
                    (String) responseMap.get(Authorization.ACCESS_TOKEN),
                    (String) responseMap.get(Authorization.REFRESH_TOKEN),
                    responseMap.containsKey(Authorization.EXPIRES_IN)
                        ? (Integer) responseMap.get(Authorization.EXPIRES_IN) : null);
            }
        };
    }

    private static String getDefaultAuthorizationUrl(Parameters connectionParameters) {
        return MapUtils.getString(connectionParameters, Authorization.AUTHORIZATION_URL);
    }

    private static String getDefaultBaseUri(Parameters connectionParameters) {
        return MapUtils.getString(connectionParameters,
            com.bytechef.component.definition.ConnectionDefinition.BASE_URI);
    }

    private static String getDefaultClientId(Parameters connectionParameters) {
        return MapUtils.getRequiredString(connectionParameters, Authorization.CLIENT_ID);
    }

    @Nullable
    private static String getDefaultClientSecret(Parameters connectionParameters) {
        return MapUtils.getString(connectionParameters, Authorization.CLIENT_SECRET);
    }

    private static String getDefaultRefreshToken(Parameters connectionParameters) {
        return MapUtils.getRequiredString(connectionParameters, Authorization.REFRESH_TOKEN);
    }

    private static PkceFunction getDefaultPkceFunction() {
        return (verifier, challenge, challengeMethod, context) -> new Authorization.Pkce(
            verifier, challenge, challengeMethod);
    }

    private String generateChallenge(String verifier, Context context) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(verifier.getBytes(StandardCharsets.UTF_8));

        return context.encoder(encoder -> encoder.base64UrlEncode(hash));
    }

    private String generateVerifier(Context context) {
        byte[] bytes = new byte[32];

        SECURE_RANDOM.nextBytes(bytes);

        return context.encoder(encoder -> encoder.base64UrlEncode(bytes));
    }

    @SuppressWarnings("PMD.UnusedPrivateMethod")
    private static String getDefaultRefreshUrl(
        Parameters connectionParameters, TokenUrlFunction tokenUrlFunction, Context context) {

        String refreshUrl = MapUtils.getString(connectionParameters, Authorization.REFRESH_URL);

        if (refreshUrl != null) {
            return refreshUrl;
        }

        try {
            return tokenUrlFunction.apply(connectionParameters, context);
        } catch (Exception e) {
            throw new ConfigurationException(e, ConnectionDefinitionErrorType.TOKEN_REFRESH_FAILED);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Boolean> getDefaultScopes(Parameters connectionParameters) {
        Object scopes = MapUtils.get(connectionParameters, Authorization.SCOPES);

        return switch (scopes) {
            case null -> Collections.emptyMap();
            case Map<?, ?> map -> (Map<String, Boolean>) map;
            case List<?> objects -> ((List<String>) objects).stream()
                .collect(Collectors.toMap(scope -> scope, scope -> true));
            default -> Arrays.stream(((String) scopes).split(","))
                .filter(Objects::nonNull)
                .filter(scope -> !scope.isBlank())
                .map(String::trim)
                .collect(Collectors.toMap(scope -> scope, scope -> true));
        };
    }

    private static String getDefaultTokenUrl(Parameters connectionParameters) {
        return MapUtils.getString(connectionParameters, Authorization.TOKEN_URL);
    }

    private OAuth2AuthorizationParameters getOAuth2AuthorizationParameters(
        String componentName, int connectionVersion, AuthorizationType authorizationType,
        Map<String, ?> connectionParameters,
        Context context) {

        if (log.isTraceEnabled()) {
            log.trace("Executing with {} authorization type.", authorizationType);
        }

        Authorization authorization = componentDefinitionRegistry.getAuthorization(
            componentName, connectionVersion, authorizationType);

        AuthorizationUrlFunction authorizationUrlFunction = authorization.getAuthorizationUrl()
            .orElse((curConnectionParameters, context1) -> getDefaultAuthorizationUrl(curConnectionParameters));
        ClientIdFunction clientIdFunction = authorization.getClientId()
            .orElse((curConnectionParameters, context1) -> getDefaultClientId(curConnectionParameters));
        ScopesFunction scopesFunction = authorization.getScopes()
            .orElse((curConnectionParameters, context1) -> getDefaultScopes(curConnectionParameters));
        OAuth2AuthorizationExtraQueryParametersFunction oAuth2AuthorizationExtraQueryParametersFunction =
            authorization.getOauth2AuthorizationExtraQueryParameters()
                .orElse((curConnectionParameters, context1) -> Map.of());

        Parameters parameters = ParametersFactory.create(connectionParameters);

        if (authorization.getType() == AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE) {
            return getOAuth2AuthorizationCodePkceParameters(
                componentName, connectionVersion, authorization, parameters, context, authorizationUrlFunction,
                clientIdFunction, scopesFunction, oAuth2AuthorizationExtraQueryParametersFunction);
        }

        try {
            if (log.isTraceEnabled()) {
                log.trace("Executing with parameters {}", parameters);
            }

            return new OAuth2AuthorizationParameters(
                authorizationUrlFunction.apply(parameters, context),
                clientIdFunction.apply(parameters, context),
                oAuth2AuthorizationExtraQueryParametersFunction.apply(parameters, context),
                scopesFunction.apply(parameters, context));
        } catch (Exception e) {
            throw new ConfigurationException(
                e, ConnectionDefinitionErrorType.INVALID_OAUTH2_AUTHORIZATION_PARAMETERS);
        }
    }

    private OAuth2AuthorizationParameters getOAuth2AuthorizationCodePkceParameters(
        String componentName, int connectionVersion, Authorization authorization, Parameters parameters,
        Context context, AuthorizationUrlFunction authorizationUrlFunction, ClientIdFunction clientIdFunction,
        ScopesFunction scopesFunction,
        OAuth2AuthorizationExtraQueryParametersFunction oAuth2AuthorizationExtraQueryParametersFunction) {

        OAuth2AuthorizationContextService authorizationContextService = requireAvailable(
            oAuth2AuthorizationContextServiceProvider, "OAuth2 authorization context service",
            ConnectionDefinitionErrorType.INVALID_OAUTH2_AUTHORIZATION_PARAMETERS);
        PkceFunction pkceFunction = authorization.getPkce()
            .orElse(getDefaultPkceFunction());

        try {
            String verifier = generateVerifier(context);

            Authorization.Pkce pkce =
                pkceFunction.apply(verifier, generateChallenge(verifier, context), "S256", context);

            Map<String, String> extraQueryParameters = new LinkedHashMap<>(
                oAuth2AuthorizationExtraQueryParametersFunction.apply(parameters, context));

            extraQueryParameters.put("code_challenge", pkce.challenge());
            extraQueryParameters.put("code_challenge_method", pkce.challengeMethod());

            Optional<ProtectedResourceUrlFunction> protectedResourceUrlFunctionOptional =
                authorization.getProtectedResourceUrl();

            if (OAuth2DiscoveryUtils.runsDiscovery(protectedResourceUrlFunctionOptional.isPresent(), parameters)) {
                OAuth2DiscoveryService discoveryService = requireAvailable(
                    oAuth2DiscoveryServiceProvider, "OAuth2 discovery service",
                    OAuth2ErrorType.DISCOVERY_NOT_AVAILABLE);

                ProtectedResourceUrlFunction protectedResourceUrlFunction = protectedResourceUrlFunctionOptional.get();

                DiscoveredAuthorizationServer authorizationServer = discoveryService.discover(
                    protectedResourceUrlFunction.apply(parameters, context));

                RegisteredClient registeredClient = discoveryService.resolveClient(authorizationServer);

                extraQueryParameters.put(Authorization.RESOURCE, authorizationServer.resource());

                String authorizationContext = authorizationContextService.seal(
                    OAuth2AuthorizationContext.ofDiscovery(
                        componentName, connectionVersion, pkce.verifier(), registeredClient, authorizationServer));

                Map<String, Boolean> scopes = scopesFunction.apply(parameters, context);

                if (scopes == null || scopes.isEmpty()) {
                    scopes = toScopes(authorizationServer.scopes());
                }

                return new OAuth2AuthorizationParameters(
                    authorizationServer.authorizationEndpoint(), registeredClient.clientId(), extraQueryParameters,
                    scopes, authorizationContext);
            }

            String authorizationContext = authorizationContextService.seal(
                OAuth2AuthorizationContext.ofPkce(componentName, connectionVersion, pkce.verifier()));

            return new OAuth2AuthorizationParameters(
                authorizationUrlFunction.apply(parameters, context), clientIdFunction.apply(parameters, context),
                extraQueryParameters, scopesFunction.apply(parameters, context), authorizationContext);
        } catch (ConfigurationException configurationException) {
            throw configurationException;
        } catch (Exception exception) {
            throw new ConfigurationException(
                exception, ConnectionDefinitionErrorType.INVALID_OAUTH2_AUTHORIZATION_PARAMETERS);
        }
    }

    private static boolean usesDiscovery(Authorization authorization) {
        Optional<ProtectedResourceUrlFunction> protectedResourceUrlFunctionOptional =
            authorization.getProtectedResourceUrl();

        return protectedResourceUrlFunctionOptional.isPresent();
    }

    private TokenUrlFunction validatingTokenUrlFunction(TokenUrlFunction tokenUrlFunction, boolean usesDiscovery) {
        return (connectionParameters, context) -> {
            String tokenUrl = tokenUrlFunction.apply(connectionParameters, context);

            validateOAuth2Url(tokenUrl, usesDiscovery);

            return tokenUrl;
        };
    }

    private RefreshUrlFunction validatingRefreshUrlFunction(
        RefreshUrlFunction refreshUrlFunction, boolean usesDiscovery) {

        return (connectionParameters, context) -> {
            String refreshUrl = refreshUrlFunction.apply(connectionParameters, context);

            validateOAuth2Url(refreshUrl, usesDiscovery);

            return refreshUrl;
        };
    }

    private void validateOAuth2Url(String url, boolean usesDiscovery) {
        try {
            if (usesDiscovery) {
                UrlValidatorUtils.validate(url, oAuth2AllowedHosts, true);
            } else {
                UrlValidatorUtils.validate(url, httpAllowedHosts);
            }
        } catch (UrlValidationException urlValidationException) {
            throw new ConfigurationException(
                "This server address isn't allowed: " + urlValidationException.getMessage() +
                    (usesDiscovery ? OAUTH2_ALLOWED_HOSTS_HINT : HTTP_ALLOWED_HOSTS_HINT),
                urlValidationException, OAuth2ErrorType.URL_NOT_ALLOWED);
        }
    }

    private static <T> T requireAvailable(ObjectProvider<T> serviceProvider, String serviceName, ErrorType errorType) {
        T service = serviceProvider.getIfAvailable();

        if (service == null) {
            throw new ConfigurationException(serviceName + " is not available in this deployment", errorType);
        }

        return service;
    }

    private static Map<String, Boolean> toScopes(@Nullable List<String> scopes) {
        Map<String, Boolean> scopeMap = new LinkedHashMap<>();

        if (scopes == null) {
            return scopeMap;
        }

        for (String scope : scopes) {
            scopeMap.put(scope, true);
        }

        return scopeMap;
    }

    private static boolean sendsSecretInBody(@Nullable String clientSecret, String tokenEndpointAuthMethod) {
        return StringUtils.isNotBlank(clientSecret) &&
            !Authorization.TOKEN_ENDPOINT_AUTH_METHOD_BASIC.equals(tokenEndpointAuthMethod) &&
            !Authorization.TOKEN_ENDPOINT_AUTH_METHOD_NONE.equals(tokenEndpointAuthMethod);
    }

    private static void applyBasicAuthentication(
        HttpRequest.Builder requestBuilder, String clientId, @Nullable String clientSecret,
        String tokenEndpointAuthMethod) {

        if (Authorization.TOKEN_ENDPOINT_AUTH_METHOD_BASIC.equals(tokenEndpointAuthMethod) &&
            StringUtils.isNotBlank(clientSecret)) {

            String credentials = EncodingUtils.urlEncode(clientId) + ":" + EncodingUtils.urlEncode(clientSecret);

            requestBuilder.header("Authorization", "Basic " + EncodingUtils.base64EncodeToString(credentials));
        }
    }

    private static void addResource(FormBodyPublisher.Builder builder, Parameters connectionParameters) {
        String resource = MapUtils.getString(connectionParameters, Authorization.RESOURCE);

        if (StringUtils.isNotBlank(resource)) {
            builder.query("resource", resource);
        }
    }

    private static ConnectionDefinition toConnectionDefinition(
        ComponentDefinition componentDefinition) {

        Optional<String> descriptionOptional = componentDefinition.getDescription();
        Optional<String> titleOptional = componentDefinition.getTitle();

        return new ConnectionDefinition(
            componentDefinition.getConnection()
                .orElseThrow(),
            componentDefinition.getName(),
            titleOptional.orElse(componentDefinition.getName()), descriptionOptional.orElse(null));
    }

    private static boolean isOAuth2AuthorizationCode(AuthorizationType authorizationType) {
        return authorizationType == AuthorizationType.OAUTH2_AUTHORIZATION_CODE ||
            authorizationType == AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE;
    }
}
