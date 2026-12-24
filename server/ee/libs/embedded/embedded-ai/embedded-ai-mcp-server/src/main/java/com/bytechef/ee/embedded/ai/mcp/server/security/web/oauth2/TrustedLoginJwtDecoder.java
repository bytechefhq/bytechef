/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception.TrustedLoginUnavailableException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.RateLimitReachedException;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jose.util.Resource;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.ParseException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Checks the signature, the issuer and the expiry of access tokens with the keys their trusted login publishes.
 *
 * <p>
 * A tenant admin chooses the address of the login, so every request it causes must use https and must not reach a
 * private address, unless the host is on the installation's allow-list. Redirects are not followed.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TrustedLoginJwtDecoder {

    static final int MAX_RESPONSE_BYTES = 64 * 1024;

    private static final Duration FAILURE_TIME_TO_LIVE = Duration.ofSeconds(30);
    private static final int MAX_JWT_DECODERS = 1000;
    private static final Duration METADATA_TIME_TO_LIVE = Duration.ofHours(1);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final Set<String> allowedHosts;
    /**
     * Anyone can name a trusted issuer in a token, so an unreachable login must not cost a request thread and a new
     * connection each time.
     */
    private final Cache<String, String> failureMessages = Caffeine.newBuilder()
        .expireAfterWrite(FAILURE_TIME_TO_LIVE)
        .maximumSize(MAX_JWT_DECODERS)
        .build();
    /**
     * HTTP/1.1, because over plain HTTP the client would offer an upgrade to HTTP/2, which a Node.js server with a
     * WebSocket listener never answers.
     */
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .version(HttpClient.Version.HTTP_1_1)
        .build();
    private final Cache<String, IssuerJwtDecoder> jwtDecoders = Caffeine.newBuilder()
        .expireAfterWrite(METADATA_TIME_TO_LIVE)
        .maximumSize(MAX_JWT_DECODERS)
        .build();

    public TrustedLoginJwtDecoder(Set<String> allowedHosts) {
        this.allowedHosts = Set.copyOf(allowedHosts);
    }

    /**
     * @throws BadJwtException                  if the token is not valid
     * @throws TrustedLoginUnavailableException if the token can't be checked now
     */
    public Jwt decode(String token, String issuerUri) {
        IssuerJwtDecoder issuerJwtDecoder = jwtDecoders.get(issuerUri, this::createJwtDecoderUnlessFailed);

        JwtDecoder jwtDecoder = issuerJwtDecoder.jwtDecoder();

        try {
            return jwtDecoder.decode(token);
        } catch (BadJwtException badJwtException) {
            throw badJwtException;
        } catch (JwtException jwtException) {
            AtomicBoolean keysRead = issuerJwtDecoder.keysRead();

            // The keys were read moments ago and none of them signed this token.
            if (keysRead.get() && ExceptionUtils.indexOfType(jwtException, RateLimitReachedException.class) >= 0) {
                throw new BadJwtException("The token is signed with an unknown key", jwtException);
            }

            throw new TrustedLoginUnavailableException(
                "The keys of the trusted login " + issuerUri + " can't be read", jwtException);
        }
    }

    /**
     * Runs under the lock of the issuer, so the requests that waited for a failed attempt end here too.
     */
    private IssuerJwtDecoder createJwtDecoderUnlessFailed(String issuerUri) {
        String failureMessage = failureMessages.getIfPresent(issuerUri);

        if (failureMessage != null) {
            throw new TrustedLoginUnavailableException(failureMessage);
        }

        try {
            return createJwtDecoder(issuerUri);
        } catch (TrustedLoginUnavailableException trustedLoginUnavailableException) {
            failureMessages.put(issuerUri, String.valueOf(trustedLoginUnavailableException.getMessage()));

            throw trustedLoginUnavailableException;
        }
    }

    private IssuerJwtDecoder createJwtDecoder(String issuerUri) {
        AtomicBoolean keysRead = new AtomicBoolean();
        JWKSource<SecurityContext> jwkSource = JWKSourceBuilder
            .create(getJwkSetUrl(issuerUri), url -> retrieveKeys(url, keysRead))
            .build();
        DefaultJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();

        jwtProcessor.setJWSKeySelector(
            new JWSVerificationKeySelector<>(Set.of(JWSAlgorithm.ES256, JWSAlgorithm.RS256), jwkSource));
        jwtProcessor.setJWSTypeVerifier(
            new DefaultJOSEObjectTypeVerifier<>(JOSEObjectType.JWT, new JOSEObjectType("at+jwt"), null));

        // The claims are checked by the validator below.
        jwtProcessor.setJWTClaimsSetVerifier((claimsSet, securityContext) -> {});

        NimbusJwtDecoder nimbusJwtDecoder = new NimbusJwtDecoder(jwtProcessor);

        nimbusJwtDecoder.setJwtValidator(
            new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(issuerUri),
                TrustedLoginJwtDecoder::validateExpiry));

        return new IssuerJwtDecoder(nimbusJwtDecoder, keysRead);
    }

    private Resource get(String url) throws IOException {
        try {
            UrlValidatorUtils.validate(url, allowedHosts, true);
        } catch (UrlValidationException urlValidationException) {
            throw new IOException(urlValidationException.getMessage(), urlValidationException);
        }

        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(url))
            .header("Accept", "application/json")
            .timeout(TIMEOUT)
            .GET()
            .build();
        CompletableFuture<HttpResponse<String>> httpResponseFuture = httpClient.sendAsync(
            httpRequest, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(), MAX_RESPONSE_BYTES));

        try {
            HttpResponse<String> httpResponse = httpResponseFuture.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);

            if (httpResponse.statusCode() != HttpStatus.OK.value()) {
                throw new UnexpectedStatus(url + " answered with status " + httpResponse.statusCode());
            }

            return new Resource(httpResponse.body(), "application/json");
        } catch (ExecutionException | TimeoutException exception) {
            throw new IOException("Unable to read " + url, exception);
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new IOException("Interrupted while reading " + url, interruptedException);
        } finally {
            httpResponseFuture.cancel(true);
        }
    }

    private URL getJwkSetUrl(String issuerUri) {
        for (String metadataUrl : getMetadataUrls(issuerUri)) {
            Map<String, Object> metadata;

            try {
                Resource resource = get(metadataUrl);

                metadata = JSONObjectUtils.parse(resource.getContent());
            } catch (UnexpectedStatus unexpectedStatus) {
                continue;
            } catch (IOException | ParseException exception) {
                throw new TrustedLoginUnavailableException(
                    "The metadata of the trusted login " + issuerUri + " can't be read", exception);
            }

            if (!issuerUri.equals(metadata.get("issuer"))) {
                throw new TrustedLoginUnavailableException(metadataUrl + " names another issuer than " + issuerUri);
            }

            try {
                return URI.create(String.valueOf(metadata.get("jwks_uri")))
                    .toURL();
            } catch (IllegalArgumentException | MalformedURLException exception) {
                throw new TrustedLoginUnavailableException(metadataUrl + " has no usable jwks_uri", exception);
            }
        }

        throw new TrustedLoginUnavailableException("The trusted login " + issuerUri + " publishes no metadata");
    }

    /**
     * The addresses an MCP client tries for the same issuer, in the same order.
     */
    private static List<String> getMetadataUrls(String issuerUri) {
        URI uri = URI.create(issuerUri);

        String origin = uri.getScheme() + "://" + uri.getRawAuthority();
        String path = StringUtils.removeEnd(StringUtils.defaultString(uri.getRawPath()), "/");

        return List.of(
            origin + "/.well-known/oauth-authorization-server" + path,
            origin + "/.well-known/openid-configuration" + path,
            origin + path + "/.well-known/openid-configuration");
    }

    private Resource retrieveKeys(URL url, AtomicBoolean keysRead) throws IOException {
        keysRead.set(false);

        Resource resource = get(url.toString());

        keysRead.set(true);

        return resource;
    }

    private static OAuth2TokenValidatorResult validateExpiry(Jwt jwt) {
        if (jwt.getExpiresAt() == null) {
            return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "The token has no expiry", null));
        }

        return OAuth2TokenValidatorResult.success();
    }

    private record IssuerJwtDecoder(JwtDecoder jwtDecoder, AtomicBoolean keysRead) {
    }

    private static class UnexpectedStatus extends IOException {

        private UnexpectedStatus(String message) {
            super(message);
        }
    }
}
