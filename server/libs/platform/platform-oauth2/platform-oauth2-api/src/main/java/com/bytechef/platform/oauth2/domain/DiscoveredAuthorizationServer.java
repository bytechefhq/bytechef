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

package com.bytechef.platform.oauth2.domain;

import java.util.List;

/**
 * @author Ivica Cardic
 */
public record DiscoveredAuthorizationServer(
    String issuer, String authorizationEndpoint, String tokenEndpoint, String registrationEndpoint, String resource,
    List<String> scopes, List<String> codeChallengeMethods, List<String> tokenEndpointAuthMethods,
    boolean authorizationResponseIssParameterSupported, boolean clientIdMetadataDocumentSupported) {

    public DiscoveredAuthorizationServer {
        scopes = scopes == null ? null : List.copyOf(scopes);
        codeChallengeMethods = codeChallengeMethods == null ? null : List.copyOf(codeChallengeMethods);
        tokenEndpointAuthMethods = tokenEndpointAuthMethods == null ? null : List.copyOf(tokenEndpointAuthMethods);
    }

    public DiscoveredAuthorizationServer(
        String issuer, String authorizationEndpoint, String tokenEndpoint, String registrationEndpoint,
        String resource, List<String> scopes, List<String> codeChallengeMethods,
        List<String> tokenEndpointAuthMethods) {

        this(
            issuer, authorizationEndpoint, tokenEndpoint, registrationEndpoint, resource, scopes,
            codeChallengeMethods, tokenEndpointAuthMethods, false);
    }

    public DiscoveredAuthorizationServer(
        String issuer, String authorizationEndpoint, String tokenEndpoint, String registrationEndpoint,
        String resource, List<String> scopes, List<String> codeChallengeMethods,
        List<String> tokenEndpointAuthMethods, boolean authorizationResponseIssParameterSupported) {

        this(
            issuer, authorizationEndpoint, tokenEndpoint, registrationEndpoint, resource, scopes,
            codeChallengeMethods, tokenEndpointAuthMethods, authorizationResponseIssParameterSupported, false);
    }
}
