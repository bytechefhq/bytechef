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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Oauth2.ClientMetadataDocument.Mode;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.oauth2.client.OAuth2ClientMetadataDocument;
import com.bytechef.platform.oauth2.client.OAuth2DiscoveryClient;
import com.bytechef.platform.oauth2.client.OAuth2DynamicClientRegistrar;
import com.bytechef.platform.oauth2.domain.DiscoveredAuthorizationServer;
import com.bytechef.platform.oauth2.domain.RegisteredClient;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class OAuth2DiscoveryServiceTest {

    private static final String REDIRECT_URI = "https://bytechef.example.com/callback";

    private final OAuth2DynamicClientRegistrar registrar = mock(OAuth2DynamicClientRegistrar.class);

    @Test
    void testResolveClientRegistersWithTheConfiguredRedirectUri() {
        DiscoveredAuthorizationServer authorizationServer = authorizationServer(
            "https://auth.example.com/r", List.of(), false);
        RegisteredClient registeredClient = new RegisteredClient("c", null, "none");

        when(registrar.register(authorizationServer, REDIRECT_URI)).thenReturn(registeredClient);

        OAuth2DiscoveryServiceImpl service = createService("https://bytechef.example.com", Mode.ENABLED);

        assertThat(service.resolveClient(authorizationServer)).isSameAs(registeredClient);
    }

    @Test
    void testResolveClientPrefersRegistrationWhenTheServerAlsoSupportsTheClientMetadataDocument() {
        DiscoveredAuthorizationServer authorizationServer = authorizationServer(
            "https://auth.example.com/r", List.of(), true);
        RegisteredClient registeredClient = new RegisteredClient("registered", null, "none");

        when(registrar.register(authorizationServer, REDIRECT_URI)).thenReturn(registeredClient);

        OAuth2DiscoveryServiceImpl service = createService("https://bytechef.example.com", Mode.ENABLED);

        assertThat(service.resolveClient(authorizationServer)).isSameAs(registeredClient);
    }

    @Test
    void testResolveClientUsesTheClientMetadataDocumentWhenTheServerHasNoRegistrationEndpoint() {
        OAuth2DiscoveryServiceImpl service = createService("https://bytechef.example.com/", Mode.ENABLED);

        RegisteredClient registeredClient = service.resolveClient(
            authorizationServer(null, List.of("none", "client_secret_basic"), true));

        assertThat(registeredClient)
            .isEqualTo(
                new RegisteredClient("https://bytechef.example.com/client-metadata.json", null, "none"));
        verifyNoInteractions(registrar);
    }

    @Test
    void testResolveClientFallsBackToRegistrationWhenTheServerSupportsNeitherRegistrationNorTheDocument() {
        DiscoveredAuthorizationServer authorizationServer = authorizationServer(null, List.of(), false);
        ConfigurationException registrationNotSupported = new ConfigurationException(
            "no registration", OAuth2ErrorType.REGISTRATION_NOT_SUPPORTED);

        when(registrar.register(authorizationServer, REDIRECT_URI)).thenThrow(registrationNotSupported);

        OAuth2DiscoveryServiceImpl service = createService("https://bytechef.example.com", Mode.ENABLED);

        assertThatThrownBy(() -> service.resolveClient(authorizationServer)).isSameAs(registrationNotSupported);
    }

    @Test
    void testResolveClientRejectsTheDocumentWhenTheServerDoesNotAcceptPublicClients() {
        OAuth2DiscoveryServiceImpl service = createService("https://bytechef.example.com", Mode.ENABLED);
        DiscoveredAuthorizationServer authorizationServer = authorizationServer(
            null, List.of("client_secret_basic"), true);

        assertThatThrownBy(() -> service.resolveClient(authorizationServer))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("does not accept public clients")
            .extracting("errorKey")
            .isEqualTo(OAuth2ErrorType.CLIENT_METADATA_DOCUMENT_UNAVAILABLE.getErrorKey());
    }

    @Test
    void testResolveClientRejectsTheDocumentWhenByteChefIsNotAtAPublicHttpsUrl() {
        OAuth2DiscoveryServiceImpl service = createService("http://127.0.0.1:5173", Mode.AUTO);
        DiscoveredAuthorizationServer authorizationServer = authorizationServer(null, List.of(), true);

        assertThatThrownBy(() -> service.resolveClient(authorizationServer))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("needs ByteChef at a public HTTPS URL")
            .extracting("errorKey")
            .isEqualTo(OAuth2ErrorType.CLIENT_METADATA_DOCUMENT_UNAVAILABLE.getErrorKey());
        verifyNoInteractions(registrar);
    }

    private OAuth2DiscoveryServiceImpl createService(String publicUrl, Mode mode) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl(publicUrl);

        ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

        oauth2.setRedirectUri(REDIRECT_URI);

        ApplicationProperties.Oauth2.ClientMetadataDocument clientMetadataDocument =
            oauth2.getClientMetadataDocument();

        clientMetadataDocument.setMode(mode);

        return new OAuth2DiscoveryServiceImpl(
            applicationProperties, new OAuth2ClientMetadataDocument(applicationProperties),
            mock(OAuth2DiscoveryClient.class), registrar);
    }

    private static DiscoveredAuthorizationServer authorizationServer(
        String registrationEndpoint, List<String> tokenEndpointAuthMethods,
        boolean clientIdMetadataDocumentSupported) {

        return new DiscoveredAuthorizationServer(
            "https://auth.example.com", "https://auth.example.com/a", "https://auth.example.com/t",
            registrationEndpoint, "https://mcp.example.com/mcp", List.of(), List.of(), tokenEndpointAuthMethods,
            false, clientIdMetadataDocumentSupported);
    }
}
