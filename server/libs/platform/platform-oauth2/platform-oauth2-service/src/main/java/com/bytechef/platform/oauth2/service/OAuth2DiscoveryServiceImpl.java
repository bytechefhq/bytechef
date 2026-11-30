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

package com.bytechef.platform.oauth2.service;

import static com.bytechef.component.definition.Authorization.TOKEN_ENDPOINT_AUTH_METHOD_NONE;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.oauth2.client.OAuth2ClientMetadataDocument;
import com.bytechef.platform.oauth2.client.OAuth2DiscoveryClient;
import com.bytechef.platform.oauth2.client.OAuth2DynamicClientRegistrar;
import com.bytechef.platform.oauth2.domain.DiscoveredAuthorizationServer;
import com.bytechef.platform.oauth2.domain.RegisteredClient;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class OAuth2DiscoveryServiceImpl implements OAuth2DiscoveryService {

    private final OAuth2ClientMetadataDocument oAuth2ClientMetadataDocument;
    private final OAuth2DiscoveryClient oAuth2DiscoveryClient;
    private final OAuth2DynamicClientRegistrar oAuth2DynamicClientRegistrar;
    private final String redirectUri;

    public OAuth2DiscoveryServiceImpl(
        ApplicationProperties applicationProperties, OAuth2ClientMetadataDocument oAuth2ClientMetadataDocument,
        OAuth2DiscoveryClient oAuth2DiscoveryClient, OAuth2DynamicClientRegistrar oAuth2DynamicClientRegistrar) {

        ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

        this.oAuth2ClientMetadataDocument = oAuth2ClientMetadataDocument;
        this.oAuth2DiscoveryClient = oAuth2DiscoveryClient;
        this.oAuth2DynamicClientRegistrar = oAuth2DynamicClientRegistrar;
        this.redirectUri = oauth2.getRedirectUri();
    }

    @Override
    public DiscoveredAuthorizationServer discover(String protectedResourceUrl) {
        return oAuth2DiscoveryClient.discover(protectedResourceUrl);
    }

    @Override
    public RegisteredClient resolveClient(DiscoveredAuthorizationServer authorizationServer) {
        if (authorizationServer.registrationEndpoint() != null ||
            !authorizationServer.clientIdMetadataDocumentSupported()) {

            return oAuth2DynamicClientRegistrar.register(authorizationServer, redirectUri);
        }

        List<String> tokenEndpointAuthMethods = authorizationServer.tokenEndpointAuthMethods();

        if (tokenEndpointAuthMethods != null && !tokenEndpointAuthMethods.isEmpty() &&
            !tokenEndpointAuthMethods.contains(TOKEN_ENDPOINT_AUTH_METHOD_NONE)) {

            throw new ConfigurationException(
                "This server signs in with a client metadata document but does not accept public clients. Use " +
                    "OAuth2 (manual) with your own OAuth app instead.",
                OAuth2ErrorType.CLIENT_METADATA_DOCUMENT_UNAVAILABLE);
        }

        Optional<String> clientIdOptional = oAuth2ClientMetadataDocument.fetchSignInClientId();

        String clientId = clientIdOptional.orElseThrow(() -> new ConfigurationException(
            "This server signs in with a client metadata document, which needs ByteChef at a public HTTPS URL " +
                "(bytechef.public-url). Use OAuth2 (manual) with your own OAuth app instead.",
            OAuth2ErrorType.CLIENT_METADATA_DOCUMENT_UNAVAILABLE));

        return new RegisteredClient(clientId, null, TOKEN_ENDPOINT_AUTH_METHOD_NONE);
    }
}
