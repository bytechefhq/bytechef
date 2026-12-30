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

package com.bytechef.platform.component.context;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.platform.component.ComponentConnection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ConnectionValueMaskerTest {

    private static final String SECRET = "Zx9/made+up=\"Key\"&42";

    @ParameterizedTest
    @ValueSource(strings = {
        "token", "access_token", "clientSecret", "password", "api_key", "X-Auth-Token", "connectionString",
        "privateKey", "value", "key"
    })
    void testASecretIsMaskedInItsExactAndUrlEncodedForm(String name) {
        ConnectionValueMasker connectionValueMasker = create(Map.of(name, SECRET));

        String urlEncodedSecret = EncodingUtils.urlEncode(SECRET);

        for (String form : List.of(SECRET, SECRET.toUpperCase(), urlEncodedSecret, urlEncodedSecret.toLowerCase())) {
            assertThat(connectionValueMasker.mask("before [" + form + "] after")).isEqualTo("before [***] after");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "clientId", "username", "tenantId", "companyId", "accountId", "accessKeyId", "publicKey", "keyspace",
        "headerPrefix", "tokenUrl", "region", "host", "email"
    })
    void testAValueWithoutASecretNameStaysVisible(String name) {
        ConnectionValueMasker connectionValueMasker = create(Map.of(name, "visible-value-1", "token", SECRET));

        assertThat(connectionValueMasker.mask("visible-value-1 " + SECRET)).isEqualTo("visible-value-1 ***");
    }

    @Test
    void testBasicCredentialsAreMasked() {
        assertThat(
            create(Map.of("username", "robot", "password", SECRET)).mask(
                "Basic " + EncodingUtils.base64EncodeToString("robot:" + SECRET))).isEqualTo("Basic ***");
        assertThat(
            create(Map.of("clientId", "robot", "clientSecret", SECRET)).mask(
                "Basic " + EncodingUtils.base64EncodeToString("robot:" + SECRET))).isEqualTo("Basic ***");
    }

    @Test
    void testTheHeaderNameOfAnApiKeyStaysVisible() {
        assertThat(create(Map.of("key", "x-check-key", "value", SECRET)).mask("x-check-key: " + SECRET))
            .isEqualTo("x-check-key: ***");
    }

    @Test
    void testAShortSecretIsMaskedOnlyAsAWholeWord() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("password", "ab12"));

        assertThat(connectionValueMasker.mask("ab12 xab12 ab123 \"ab12\"")).isEqualTo("*** xab12 ab123 \"***\"");
    }

    @Test
    void testCredentialsInsideAnAddressAreMasked() {
        ConnectionValueMasker connectionValueMasker = create(
            Map.of("url", "https://robot:p%40ss-word@api.acme.example/hooks?api-version=2024&access_token=s1g2n3s4"));

        assertThat(
            connectionValueMasker.mask(
                "https://robot:p%40ss-word@api.acme.example/hooks?api-version=2024 p@ss-word s1g2n3s4"))
                    .isEqualTo("https://robot:***@api.acme.example/hooks?api-version=2024 *** ***");
        assertThat(create(Map.of("url", "https://t0ken-only@api.acme.example")).mask("t0ken-only api.acme.example"))
            .isEqualTo("*** api.acme.example");
    }

    @Test
    void testNestedAndEmptyValues() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("apiToken", "");
        parameters.put("token", null);
        parameters.put("nested", Map.of("apiKey", SECRET));

        assertThat(create(parameters).mask("a " + SECRET + " b")).isEqualTo("a *** b");
        assertThat(new ConnectionValueMasker(null).mask("anything")).isEqualTo("anything");
    }

    @Test
    void testConstantHeadersOfAnAuthorizationAreHiddenOnlyByName() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("value", SECRET, "clientId", "client-id-1"));

        Map<String, List<String>> headers = Map.of(
            "api-key", List.of(SECRET), "User-Agent", List.of("ByteChef"), "Linkedin-Version", List.of("202504"),
            "Accept-Encoding", List.of("gzip,deflate"), "x-myobapi-key", List.of("client-id-1"));

        connectionValueMasker.addAuthorization(ApplyResponse.ofHeaders(headers));

        Map<String, List<String>> maskedHeaders = connectionValueMasker.maskHeaders(headers);

        assertThat(maskedHeaders.values()).containsOnly(List.of("***"));
        assertThat(maskedHeaders).containsKeys("User-Agent", "Linkedin-Version", "Accept-Encoding");

        String text = "at com.bytechef.Main 202504 gzip,deflate client-id-1 ";

        assertThat(connectionValueMasker.mask(text + SECRET)).isEqualTo(text + "***");
    }

    @Test
    void testAFetchedTokenIsMasked() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("clientId", "client-id-1"));

        connectionValueMasker.addAuthorization(
            ApplyResponse.ofHeaders(Map.of("Authorization", List.of("Bearer fetched-token-1"))));
        connectionValueMasker.addAuthorization(
            ApplyResponse.ofQueryParameters(Map.of("access_token", List.of("fetched-token-2"))));

        assertThat(connectionValueMasker.mask("Bearer fetched-token-1 fetched-token-2")).isEqualTo("Bearer *** ***");
    }

    @Test
    void testACutNeverSplitsASecret() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", "made-up-secret-0123456789"));

        for (int position = 70; position <= 105; position++) {
            String text = "x".repeat(position) + "made-up-secret-0123456789" + "y".repeat(200);

            String cutText = connectionValueMasker.cut(text, 100);

            assertThat(cutText).hasSizeLessThanOrEqualTo(100);
            assertThat(connectionValueMasker.mask(cutText)).doesNotContain("made");
        }
    }

    @ParameterizedTest
    @MethodSource("getProviderExceptions")
    void testAProviderExceptionKeepsItsTypeAndStatus(ProviderException providerException) {
        ProviderException maskedProviderException = create(Map.of("token", SECRET)).mask(providerException);

        assertThat(maskedProviderException).isNotSameAs(providerException)
            .hasSameClassAs(providerException)
            .hasMessageContaining("***")
            .hasMessageNotContaining(SECRET)
            .hasCause(providerException.getCause());
        assertThat(maskedProviderException.getStatusCode()).isEqualTo(providerException.getStatusCode());
        assertThat(maskedProviderException.getRetryAfter()).isEqualTo(providerException.getRetryAfter());
        assertThat(maskedProviderException.isRetryable()).isEqualTo(providerException.isRetryable());
        assertThat(maskedProviderException.getStackTrace()).isEqualTo(providerException.getStackTrace());
    }

    @Test
    void testAProviderExceptionWithoutASecretIsReturnedUnchanged() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", SECRET));

        ProviderException providerException = new ProviderException(500, "plain");
        ProviderException providerExceptionWithoutMessage = new ProviderException(500);

        assertThat(connectionValueMasker.mask(providerException)).isSameAs(providerException);
        assertThat(connectionValueMasker.mask(providerExceptionWithoutMessage))
            .isSameAs(providerExceptionWithoutMessage);
    }

    @Test
    void testAnUnknownProviderExceptionTypeIsReturnedUnchanged() {
        ProviderException providerException = new ProviderException(500, SECRET) {};

        assertThat(create(Map.of("token", SECRET)).mask(providerException)).isSameAs(providerException);
    }

    private static Stream<ProviderException> getProviderExceptions() {
        Map<String, List<String>> headers = Map.of("Retry-After", List.of("30"));

        return Stream.of(
            ProviderException.getProviderException(400, SECRET, headers),
            ProviderException.getProviderException(401, SECRET, headers),
            ProviderException.getProviderException(403, SECRET),
            ProviderException.getProviderException(404, SECRET),
            ProviderException.getProviderException(429, SECRET, headers),
            new ProviderException(502, "bad " + SECRET, new IllegalStateException("cause")));
    }

    private static ConnectionValueMasker create(Map<String, ?> parameters) {
        return new ConnectionValueMasker(
            new ComponentConnection("httpClient", 1, 1L, parameters, AuthorizationType.CUSTOM));
    }
}
