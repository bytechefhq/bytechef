/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.handler.reader;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record OpenApiConnection(List<String> serverUrls, Map<AuthorizationType, OAuth2Flow> oAuth2Flows) {

    private static final Map<String, AuthorizationType> AUTHORIZATION_TYPES = Map.of(
        "authorizationCode", AuthorizationType.OAUTH2_AUTHORIZATION_CODE,
        "clientCredentials", AuthorizationType.OAUTH2_CLIENT_CREDENTIALS,
        "implicit", AuthorizationType.OAUTH2_IMPLICIT_CODE,
        "password", AuthorizationType.OAUTH2_RESOURCE_OWNER_PASSWORD);

    static OpenApiConnection of(String specification) {
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));

        Map<?, ?> document = toMap(yaml.load(specification));

        List<String> serverUrls = readServerUrls(document);

        return new OpenApiConnection(
            serverUrls, readOAuth2Flows(document, serverUrls.isEmpty() ? null : serverUrls.getFirst()));
    }

    @Nullable
    OAuth2Flow fetchOAuth2Flow(AuthorizationType authorizationType) {
        return oAuth2Flows.get(authorizationType);
    }

    private static Map<AuthorizationType, OAuth2Flow> readOAuth2Flows(
        Map<?, ?> document, @Nullable String serverUrl) {

        Map<AuthorizationType, OAuth2Flow> oAuth2Flows = new LinkedHashMap<>();

        Map<?, ?> components = toMap(document.get("components"));

        Map<?, ?> securitySchemes = toMap(components.get("securitySchemes"));

        for (Object securityScheme : securitySchemes.values()) {
            Map<?, ?> flows = toMap(toMap(securityScheme).get("flows"));

            AUTHORIZATION_TYPES.forEach((flowName, authorizationType) -> {
                Map<?, ?> flow = toMap(flows.get(flowName));

                if (!flow.isEmpty()) {
                    oAuth2Flows.putIfAbsent(authorizationType, toOAuth2Flow(flow, serverUrl));
                }
            });
        }

        return oAuth2Flows;
    }

    private static List<String> readServerUrls(Map<?, ?> document) {
        List<String> serverUrls = new ArrayList<>();

        if (document.get("servers") instanceof List<?> servers) {
            for (Object server : servers) {
                if (toMap(server).get("url") instanceof String url &&
                    StringUtils.startsWithAny(url, "http://", "https://")) {

                    serverUrls.add(StringUtils.removeEnd(url, "/"));
                }
            }
        }

        return serverUrls;
    }

    private static Map<?, ?> toMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static OAuth2Flow toOAuth2Flow(Map<?, ?> flow, @Nullable String serverUrl) {
        Map<String, Boolean> scopes = new LinkedHashMap<>();

        for (Object scopeName : toMap(flow.get("scopes")).keySet()) {
            scopes.put(String.valueOf(scopeName), false);
        }

        return new OAuth2Flow(
            toUrl(flow.get("authorizationUrl"), serverUrl), toUrl(flow.get("refreshUrl"), serverUrl), scopes,
            toUrl(flow.get("tokenUrl"), serverUrl));
    }

    private static @Nullable String toUrl(@Nullable Object value, @Nullable String serverUrl) {
        if (!(value instanceof String url) || StringUtils.isBlank(url)) {
            return null;
        }

        if (StringUtils.startsWith(url, "/") && serverUrl != null) {
            URI serverUri = URI.create(serverUrl);

            URI resolvedUri = serverUri.resolve(url);

            return resolvedUri.toString();
        }

        return url;
    }

    record OAuth2Flow(
        @Nullable String authorizationUrl, @Nullable String refreshUrl, Map<String, Boolean> scopes,
        @Nullable String tokenUrl) {
    }
}
