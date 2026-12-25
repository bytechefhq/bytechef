/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.factories.DefaultJWSSignerFactory;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A small authorization server on localhost that publishes its metadata and its keys.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class TestAuthorizationServer implements AutoCloseable {

    private final HttpServer httpServer;
    private final Map<String, Response> responses = new ConcurrentHashMap<>();
    private final List<String> requestedPaths = new CopyOnWriteArrayList<>();
    private final List<String> requestedUpgrades = new CopyOnWriteArrayList<>();

    public TestAuthorizationServer() {
        try {
            httpServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException ioException) {
            throw new IllegalStateException(ioException);
        }

        httpServer.createContext("/", exchange -> {
            String path = exchange.getRequestURI()
                .getPath();

            requestedPaths.add(path);
            requestedUpgrades.addAll(
                exchange.getRequestHeaders()
                    .getOrDefault("Upgrade", List.of()));

            Response response = responses.getOrDefault(path, new Response(404, "", null));

            byte[] bytes = response.body()
                .getBytes(StandardCharsets.UTF_8);

            if (response.location() != null) {
                exchange.getResponseHeaders()
                    .add("Location", response.location());
            }

            exchange.sendResponseHeaders(response.status(), bytes.length == 0 ? -1 : bytes.length);

            exchange.getResponseBody()
                .write(bytes);

            exchange.close();
        });

        httpServer.start();
    }

    @Override
    public void close() {
        httpServer.stop(0);
    }

    public String getBaseUrl() {
        InetSocketAddress address = httpServer.getAddress();

        return "http://localhost:" + address.getPort();
    }

    public List<String> getRequestedPaths() {
        return List.copyOf(requestedPaths);
    }

    public List<String> getRequestedUpgrades() {
        return List.copyOf(requestedUpgrades);
    }

    public void publishKeys(JWK... jwks) {
        JWKSet jwkSet = new JWKSet(List.of(jwks));

        respond("/jwks", 200, jwkSet.toString());
    }

    public void publishMetadata(String path, String issuerUri) {
        respond(path, 200, """
            {"issuer":"%s","jwks_uri":"%s/jwks"}""".formatted(issuerUri, getBaseUrl()));
    }

    public void redirect(String path, String location) {
        responses.put(path, new Response(302, "", location));
    }

    public void respond(String path, int status, String body) {
        responses.put(path, new Response(status, body, null));
    }

    public static String sign(JWK jwk, JWSAlgorithm jwsAlgorithm, JWTClaimsSet jwtClaimsSet) {
        return sign(jwk, jwsAlgorithm, JOSEObjectType.JWT, jwtClaimsSet);
    }

    public static String sign(
        JWK jwk, JWSAlgorithm jwsAlgorithm, JOSEObjectType joseObjectType, JWTClaimsSet jwtClaimsSet) {

        SignedJWT signedJWT = new SignedJWT(
            new JWSHeader.Builder(jwsAlgorithm)
                .keyID(jwk.getKeyID())
                .type(joseObjectType)
                .build(),
            jwtClaimsSet);

        try {
            JWSSigner jwsSigner = new DefaultJWSSignerFactory().createJWSSigner(jwk, jwsAlgorithm);

            signedJWT.sign(jwsSigner);
        } catch (JOSEException joseException) {
            throw new IllegalStateException(joseException);
        }

        return signedJWT.serialize();
    }

    private record Response(int status, String body, String location) {
    }
}
