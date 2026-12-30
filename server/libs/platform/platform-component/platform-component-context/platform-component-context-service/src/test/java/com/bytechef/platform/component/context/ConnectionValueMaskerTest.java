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
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.exception.ComponentErrorType;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ConnectionValueMaskerTest {

    private static final String SECRET = "Zx9/made+up=\"Key\"&42";

    @Test
    void testEncodedFormsAreMasked() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("anything", SECRET));

        HexFormat hexFormat = HexFormat.of();

        String urlEncodedSecret = EncodingUtils.urlEncode(SECRET);

        List<String> forms = List.of(
            SECRET, SECRET.toLowerCase(), SECRET.toUpperCase(), urlEncodedSecret, urlEncodedSecret.toLowerCase(),
            EncodingUtils.urlEncode(urlEncodedSecret), "Zx9\\/made+up=\\\"Key\\\"\\u002642",
            "Zx9/made+up=&quot;Key&quot;&amp;42", hexFormat.formatHex(SECRET.getBytes(StandardCharsets.UTF_8)));

        for (String form : forms) {
            assertThat(connectionValueMasker.mask("before [" + form + "] after")).isEqualTo("before [***] after");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "a", "ab", "user:", "longer-user-name:"
    })
    void testBase64FormsAreMaskedAtEveryPosition(String prefix) {
        ConnectionValueMasker connectionValueMasker = create(Map.of("password", SECRET));

        String base64Value = EncodingUtils.base64EncodeToString(prefix + SECRET);
        String base64UrlValue = EncodingUtils.urlEncodeBase64ToString(prefix + SECRET + "tail");

        assertThat(connectionValueMasker.mask("Basic " + base64Value + " after")).isEqualTo("Basic *** after");
        assertThat(connectionValueMasker.mask("[" + base64UrlValue + "]")).isEqualTo("[***]");
        assertThat(connectionValueMasker.mask("[" + EncodingUtils.urlEncode(base64Value) + "]")).isEqualTo("[***]");
    }

    @Test
    void testShortAndCommonAndPublicValuesStayVisible() {
        ConnectionValueMasker connectionValueMasker = create(
            Map.of(
                "ssl", "true", "mode", "fast", "region", "eu-west-1", "host", "api.acme.example", "baseUri",
                "https://api.acme.example/v2", "headerPrefix", "Zoho-oauthtoken", "scopes", "contacts.read", "port",
                "8443", "token", SECRET));

        String text = "true fast eu-west-1 https://api.acme.example/v2/x:8443 Zoho-oauthtoken contacts.read ";

        assertThat(connectionValueMasker.mask(text + SECRET)).isEqualTo(text + "***");
    }

    @Test
    void testAShortSecretIsMaskedOnlyAsAWholeWord() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("password", "ab12"));

        assertThat(connectionValueMasker.mask("ab12 xab12 ab123 \"ab12\" %22ab12%22 \\nab12"))
            .isEqualTo("*** xab12 ab123 \"***\" %22***%22 \\n***");
    }

    @Test
    void testATypedValueStaysVisibleUnlessItEqualsASecret() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", SECRET));

        assertThat(connectionValueMasker.mask("typed=orange, also=" + SECRET)).isEqualTo("typed=orange, also=***");
    }

    @Test
    void testCredentialsInsideAnAddressAreMasked() {
        ConnectionValueMasker connectionValueMasker = create(
            Map.of(
                "url",
                "https://robot:p%40ss-word@api.acme.example/hooks/T0A1B2C3D4E5F6G7H8?api-version=2024&sig=s1g2n3"));

        assertThat(
            connectionValueMasker.mask(
                "https://robot:p%40ss-word@api.acme.example/hooks/T0A1B2C3D4E5F6G7H8?api-version=2024 p@ss-word"))
                    .isEqualTo("https://robot:***@api.acme.example/hooks/***?api-version=2024 ***");
    }

    @Test
    void testALongMultilineSecretIsMasked() {
        StringBuilder sb = new StringBuilder("-----BEGIN MADE UP-----\n");

        for (int i = 0; i < 60; i++) {
            sb.append("line+%d/of/the/made+up/key+without/meaning/ABCDEFGH==".formatted(i));
            sb.append('\n');
        }

        String secret = sb.toString();

        ConnectionValueMasker connectionValueMasker = create(Map.of("privateKey", secret));

        assertThat(connectionValueMasker.mask("[" + secret.trim() + "]")).isEqualTo("[***]");
        assertThat(connectionValueMasker.mask("[" + EncodingUtils.urlEncode(secret.trim()) + "]")).isEqualTo("[***]");
        assertThat(connectionValueMasker.mask("line+7/of/the/made+up/key+without/meaning/ABCDEFGH=="))
            .isEqualTo("***");
    }

    @Test
    void testAnApiKeyNameStaysVisibleAndAKeyWithoutAValueIsMasked() {
        assertThat(create(Map.of("key", "x-check-key", "value", SECRET)).mask("x-check-key: " + SECRET))
            .isEqualTo("x-check-key: ***");
        assertThat(create(Map.of("key", "a1b2c3d4e5", "token", SECRET)).mask("a1b2c3d4e5")).isEqualTo("***");
    }

    @Test
    void testNestedAndEmptyValues() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("empty", "");
        parameters.put("nothing", null);
        parameters.put("nested", Map.of("inner", List.of(SECRET)));

        assertThat(create(parameters).mask("a " + SECRET + " b")).isEqualTo("a *** b");
    }

    @Test
    void testNothingIsMaskedWithoutAConnection() {
        assertThat(new ConnectionValueMasker(null).mask("anything")).isEqualTo("anything");
    }

    @Test
    void testOldAuthorizationValuesAreDropped() {
        ConnectionValueMasker connectionValueMasker = create(Map.of());

        for (int i = 0; i < 30; i++) {
            connectionValueMasker.addAuthorization(
                ApplyResponse.ofHeaders(Map.of("X-Signature", List.of("made-up-signature-" + (100 + i)))));
        }

        assertThat(connectionValueMasker.mask("made-up-signature-129")).isEqualTo("***");
        assertThat(connectionValueMasker.mask("made-up-signature-100")).isEqualTo("made-up-signature-100");
    }

    @Test
    void testAnExceptionWithoutAConnectionValueIsReturnedUnchanged() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", SECRET));

        Exception exception = new IllegalStateException("plain", new RuntimeException("cause"));

        assertThat(connectionValueMasker.mask(exception)).isSameAs(exception);
    }

    @Test
    void testAnExceptionKeepsItsTypeAndStatus() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", SECRET));

        ProviderException providerException = new ProviderException(503, "bad " + SECRET);

        Exception maskedException = connectionValueMasker.mask(
            new IllegalArgumentException("wrapped " + SECRET, providerException));

        assertThat(maskedException).isInstanceOf(IllegalArgumentException.class)
            .hasMessage("wrapped ***");
        assertThat(maskedException.getCause()).hasMessage("bad ***");
        assertThat(ProviderException.isRetryable(maskedException)).isTrue();
        assertThat(maskedException.getStackTrace()[0].getMethodName())
            .isEqualTo("testAnExceptionKeepsItsTypeAndStatus");
    }

    @Test
    void testAConfigurationExceptionKeepsItsErrorType() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("token", SECRET));

        Exception maskedException = connectionValueMasker.mask(
            new ConfigurationException(
                new RuntimeException("bad " + SECRET), ComponentErrorType.INVALID_CONTEXT_ARGUMENT));

        assertThat(maskedException).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> {
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ComponentErrorType.INVALID_CONTEXT_ARGUMENT.getErrorKey());
                assertThat(configurationException.getMessage()).doesNotContain(SECRET);
            });
    }

    @Test
    void testAnObtainedPublicHeaderValueStaysVisibleInTexts() {
        ConnectionValueMasker connectionValueMasker = create(Map.of("region", "eu-west-1", "token", SECRET));

        connectionValueMasker.addAuthorization(
            ApplyResponse.ofHeaders(
                Map.of(
                    "Accept", List.of("application/json"), "Version", List.of("2022-06-28"), "Area",
                    List.of("eu-west-1"), "Authorization", List.of("Token token=obtained1234"))));

        assertThat(connectionValueMasker.mask("application/json 2022-06-28 eu-west-1 obtained1234"))
            .isEqualTo("application/json 2022-06-28 eu-west-1 ***");
    }

    private static ConnectionValueMasker create(Map<String, ?> parameters) {
        return new ConnectionValueMasker(
            new ComponentConnection("httpClient", 1, 1L, parameters, AuthorizationType.CUSTOM));
    }
}
