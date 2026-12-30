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

package com.bytechef.security.web.oauth2;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
final class TestSocialProviderServer implements AutoCloseable {

    static final String CLIENT_ID = "client-id";
    static final String PROVIDER_ID = "12345";

    private static final String GOOGLE_ISSUER = "https://accounts.google.com";

    private volatile String email;
    private volatile boolean emailVerified = true;
    private final HttpServer httpServer;
    private volatile String nonce;
    private final RSAKey rsaKey;

    TestSocialProviderServer() throws IOException, JOSEException {
        this.rsaKey = new RSAKeyGenerator(2048)
            .algorithm(JWSAlgorithm.RS256)
            .keyID("key")
            .generate();
        this.httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/jwks", exchange -> respond(exchange, new JWKSet(rsaKey).toString()));
        httpServer.createContext("/token", exchange -> respond(exchange, getTokenResponse()));
        httpServer.createContext("/user", exchange -> respond(exchange, getUserResponse()));
        httpServer.createContext("/user/emails", exchange -> respond(exchange, getUserEmailsResponse()));

        httpServer.start();
    }

    @Override
    public void close() {
        httpServer.stop(0);
    }

    ClientRegistration redirect(ClientRegistration clientRegistration) {
        InetSocketAddress address = httpServer.getAddress();

        String baseUrl = "http://localhost:" + address.getPort();

        return ClientRegistration.withClientRegistration(clientRegistration)
            .jwkSetUri(baseUrl + "/jwks")
            .tokenUri(baseUrl + "/token")
            .userInfoUri(baseUrl + "/user")
            .build();
    }

    void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    void setNonce(String nonce) {
        this.nonce = nonce;
    }

    void setUser(String email) {
        this.email = email;
    }

    private String getTokenResponse() {
        Instant now = Instant.now();

        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
            .audience(CLIENT_ID)
            .claim("email", email)
            .claim("email_verified", emailVerified)
            .claim("family_name", "Name")
            .claim("given_name", "Changed")
            .claim("nonce", nonce)
            .expirationTime(Date.from(now.plusSeconds(300)))
            .issueTime(Date.from(now))
            .issuer(GOOGLE_ISSUER)
            .subject(PROVIDER_ID)
            .build();

        SignedJWT signedJwt = new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("key")
                .build(),
            claimsSet);

        try {
            signedJwt.sign(new RSASSASigner(rsaKey));
        } catch (JOSEException joseException) {
            throw new IllegalStateException(joseException);
        }

        return """
            {"access_token":"access-token","token_type":"Bearer","expires_in":300,"id_token":"%s"}
            """
            .formatted(signedJwt.serialize());
    }

    private String getUserEmailsResponse() {
        return """
            [{"email":"%s","primary":true,"verified":%s}]
            """
            .formatted(email, emailVerified);
    }

    private String getUserResponse() {
        return """
            {"id":%1$s,"sub":"%1$s","email":"%2$s","name":"Changed Name","given_name":"Changed","family_name":"Name"}
            """
            .formatted(PROVIDER_ID, email);
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
            .add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(bytes);
        }
    }
}
