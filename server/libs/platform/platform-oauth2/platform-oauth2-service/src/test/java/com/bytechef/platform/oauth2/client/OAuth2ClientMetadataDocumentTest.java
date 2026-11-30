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

package com.bytechef.platform.oauth2.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Oauth2.ClientMetadataDocument.Mode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class OAuth2ClientMetadataDocumentTest {

    @Test
    void testNormalizeBaseUrlStripsTrailingSlashesAndKeepsAPathPrefix() {
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://bytechef.example.com/"))
            .isEqualTo("https://bytechef.example.com");
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://example.com/bytechef//"))
            .isEqualTo("https://example.com/bytechef");
    }

    @Test
    void testNormalizeBaseUrlLowercasesTheHostAndDropsTheDefaultPort() {
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://ByteChef.Example.com:443"))
            .isEqualTo("https://bytechef.example.com");
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://bytechef.example.com:8443/"))
            .isEqualTo("https://bytechef.example.com:8443");
    }

    @Test
    void testNormalizeBaseUrlRejectsUrlsTheAuthorizationServerCannotMatchExactly() {
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("http://bytechef.example.com")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://user@bytechef.example.com")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://bytechef.example.com?a=b")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://bytechef.example.com#top")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl("https://bytechef.example.com/a/../b")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl(" ")).isNull();
        assertThat(OAuth2ClientMetadataDocument.normalizeBaseUrl(null)).isNull();
    }

    @Test
    void testFetchDocumentDescribesAPublicClientWhoseClientIdIsTheDocumentUrl() {
        OAuth2ClientMetadataDocument clientMetadataDocument = create(
            "https://bytechef.example.com/", "https://bytechef.example.com/callback", Mode.AUTO);

        Optional<Map<String, Object>> documentOptional = clientMetadataDocument.fetchDocument();

        assertThat(documentOptional).hasValueSatisfying(document -> assertThat(document).containsExactly(
            Map.entry("client_id", "https://bytechef.example.com/client-metadata.json"),
            Map.entry("client_name", "ByteChef"),
            Map.entry("client_uri", "https://bytechef.example.com"),
            Map.entry("redirect_uris", List.of("https://bytechef.example.com/callback")),
            Map.entry("grant_types", List.of("authorization_code", "refresh_token")),
            Map.entry("response_types", List.of("code")),
            Map.entry("token_endpoint_auth_method", "none")));
    }

    @Test
    void testFetchDocumentIsEmptyWhenDisabledOrThePublicUrlIsNotHttps() {
        OAuth2ClientMetadataDocument disabled = create(
            "https://bytechef.example.com", "https://bytechef.example.com/callback", Mode.DISABLED);
        OAuth2ClientMetadataDocument httpPublicUrl = create(
            "http://127.0.0.1:5173", "http://127.0.0.1:5173/callback", Mode.ENABLED);

        assertThat(disabled.fetchDocument()).isEmpty();
        assertThat(httpPublicUrl.fetchDocument()).isEmpty();
    }

    @Test
    void testFetchSignInClientIdWhenEnabledTrustsAnyHttpsHost() {
        OAuth2ClientMetadataDocument clientMetadataDocument = create(
            "https://10.0.0.5", "https://10.0.0.5/callback", Mode.ENABLED);

        assertThat(clientMetadataDocument.fetchSignInClientId()).hasValue("https://10.0.0.5/client-metadata.json");
    }

    @Test
    void testFetchSignInClientIdRequiresAnHttpsRedirectUri() {
        OAuth2ClientMetadataDocument clientMetadataDocument = create(
            "https://bytechef.example.com", "http://bytechef.example.com/callback", Mode.ENABLED);

        assertThat(clientMetadataDocument.fetchSignInClientId()).isEmpty();
    }

    @Test
    void testFetchSignInClientIdInAutoModeRequiresPublicAddresses() {
        OAuth2ClientMetadataDocument publicAddress = create(
            "https://8.8.8.8", "https://8.8.8.8/callback", Mode.AUTO);
        OAuth2ClientMetadataDocument privateAddress = create(
            "https://10.0.0.5", "https://10.0.0.5/callback", Mode.AUTO);
        OAuth2ClientMetadataDocument privateRedirectUri = create(
            "https://8.8.8.8", "https://127.0.0.1/callback", Mode.AUTO);
        OAuth2ClientMetadataDocument unresolvableHost = create(
            "https://bytechef.invalid", "https://bytechef.invalid/callback", Mode.AUTO);

        assertThat(publicAddress.fetchSignInClientId()).hasValue("https://8.8.8.8/client-metadata.json");
        assertThat(privateAddress.fetchSignInClientId()).isEmpty();
        assertThat(privateRedirectUri.fetchSignInClientId()).isEmpty();
        assertThat(unresolvableHost.fetchSignInClientId()).isEmpty();
    }

    @Test
    void testFetchSignInClientIdIsEmptyWhenDisabled() {
        OAuth2ClientMetadataDocument clientMetadataDocument = create(
            "https://8.8.8.8", "https://8.8.8.8/callback", Mode.DISABLED);

        assertThat(clientMetadataDocument.fetchSignInClientId()).isEmpty();
    }

    private static OAuth2ClientMetadataDocument create(String publicUrl, String redirectUri, Mode mode) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl(publicUrl);

        ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

        oauth2.setRedirectUri(redirectUri);

        ApplicationProperties.Oauth2.ClientMetadataDocument clientMetadataDocument =
            oauth2.getClientMetadataDocument();

        clientMetadataDocument.setMode(mode);

        return new OAuth2ClientMetadataDocument(applicationProperties);
    }
}
