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

package com.bytechef.platform.botframework;

import com.bytechef.commons.util.JsonUtils;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
class StubDocumentFetcher implements BotFrameworkKeys.DocumentFetcher {

    static final String METADATA_URL = "https://login.botframework.com/v1/.well-known/openidconfiguration";
    static final String KEYS_URL = "https://login.botframework.com/v1/.well-known/keys";

    private final List<URI> fetchedUris = new ArrayList<>();
    private boolean failing;
    private String keysDocument = "{\"keys\": []}";
    private String metadataDocument = metadataDocument(KEYS_URL);

    @Override
    public String fetch(URI uri) throws IOException {
        fetchedUris.add(uri);

        if (failing) {
            throw new IOException("Microsoft cannot be reached");
        }

        return METADATA_URL.equals(uri.toString()) ? metadataDocument : keysDocument;
    }

    int getFetchCount() {
        return (int) fetchedUris.stream()
            .filter(uri -> METADATA_URL.equals(uri.toString()))
            .count();
    }

    List<URI> getFetchedUris() {
        return fetchedUris;
    }

    void setFailing(boolean failing) {
        this.failing = failing;
    }

    @SafeVarargs
    final void setKeys(Map<String, ?>... keys) {
        keysDocument = JsonUtils.write(Map.of("keys", List.of(keys)));
    }

    void setKeysDocument(String keysDocument) {
        this.keysDocument = keysDocument;
    }

    void setMetadataDocument(String metadataDocument) {
        this.metadataDocument = metadataDocument;
    }

    static KeyPair generateKeyPair(int keySize) {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(keySize);

            return keyPairGenerator.generateKeyPair();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static Map<String, Object> jsonWebKey(String keyId, KeyPair keyPair, String... endorsements) {
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();

        return Map.of(
            "kty", "RSA", "use", "sig", "kid", keyId, "n", encode(publicKey.getModulus()), "e",
            encode(publicKey.getPublicExponent()), "endorsements", List.of(endorsements));
    }

    static String metadataDocument(String keysUrl) {
        return JsonUtils.write(Map.of("issuer", "https://api.botframework.com", "jwks_uri", keysUrl));
    }

    private static String encode(BigInteger number) {
        Base64.Encoder encoder = Base64.getUrlEncoder();
        Base64.Encoder encoderWithoutPadding = encoder.withoutPadding();

        return encoderWithoutPadding.encodeToString(number.toByteArray());
    }
}
