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

package com.bytechef.platform.notification.delivery;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.DefaultUriBuilderFactory;
import org.springframework.web.util.UriTemplateHandler;

/**
 * @author Ivica Cardic
 */
@Component
public class WebhookNotificationClient {

    private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    private static final int READ_TIMEOUT_MILLIS = 30_000;
    private static final String DEFAULT_ACCEPT_HEADER =
        "text/plain, application/json, application/yaml, application/xml, text/xml, application/*+json, application/*+xml, */*";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final int MAX_BODY_BYTES = 4000;
    private static final int MAX_BODY_CHARACTERS = 1000;

    private final RestClient restClient;
    private final UriTemplateHandler uriTemplateHandler;

    public WebhookNotificationClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        requestFactory.setReadTimeout(READ_TIMEOUT_MILLIS);

        this.restClient = RestClient.builder()
            .requestFactory(requestFactory)
            .build();

        DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();

        uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.URI_COMPONENT);

        this.uriTemplateHandler = uriBuilderFactory;
    }

    public WebhookResponse post(WebhookDelivery webhookDelivery, WebhookPayload webhookPayload) {
        URI uri = toUri(webhookDelivery.url());
        String host = uri.getHost();
        String payloadJson = webhookPayload.json();

        HttpHeaders httpHeaders = new HttpHeaders();

        httpHeaders.set(HttpHeaders.ACCEPT, DEFAULT_ACCEPT_HEADER);

        for (Map.Entry<String, String> header : webhookDelivery.headers()
            .entrySet()) {

            if (!WebhookReservedHeaders.isReserved(header.getKey())) {
                httpHeaders.set(header.getKey(), header.getValue());
            }
        }

        httpHeaders.setContentType(MediaType.APPLICATION_JSON);

        Instant suppliedTimestamp = webhookDelivery.timestamp();
        String suppliedDeliveryId = webhookDelivery.deliveryId();

        long timestamp = suppliedTimestamp == null ? System.currentTimeMillis() : suppliedTimestamp.toEpochMilli();

        if (webhookDelivery.eventType() != null) {
            httpHeaders.set("X-ByteChef-Event", webhookDelivery.eventType());
            httpHeaders.set("X-ByteChef-Timestamp", String.valueOf(timestamp));
            httpHeaders.set("X-ByteChef-Delivery",
                suppliedDeliveryId == null ? String.valueOf(UUID.randomUUID()) : suppliedDeliveryId);
        }

        String secret = webhookDelivery.secret();

        if (secret != null && !secret.isBlank()) {
            httpHeaders.set(
                "X-ByteChef-Signature", "t=" + timestamp + ",v1=" + sign(secret, timestamp + "." + payloadJson));
        }

        try {
            return restClient.post()
                .uri(uri)
                .headers(requestHeaders -> requestHeaders.putAll(httpHeaders))
                .body(payloadJson.getBytes(StandardCharsets.UTF_8))
                .exchangeForRequiredValue((clientHttpRequest, clientHttpResponse) -> {
                    HttpStatusCode statusCode = clientHttpResponse.getStatusCode();
                    String responseBody = readBody(clientHttpResponse);

                    if (!statusCode.is2xxSuccessful()) {
                        throw new RestClientResponseException(
                            "HTTP " + statusCode.value(), statusCode, clientHttpResponse.getStatusText(),
                            clientHttpResponse.getHeaders(),
                            responseBody == null ? null : responseBody.getBytes(StandardCharsets.UTF_8),
                            StandardCharsets.UTF_8);
                    }

                    return new WebhookResponse(statusCode.value(), responseBody);
                });
        } catch (RestClientResponseException restClientResponseException) {
            HttpStatusCode statusCode = restClientResponseException.getStatusCode();
            String responseBody = restClientResponseException.getResponseBodyAsString(StandardCharsets.UTF_8);

            throw new WebhookDeliveryException(
                "Webhook delivery to " + host + " returned HTTP " + statusCode.value(), statusCode.value(),
                restClientResponseException, responseBody.isEmpty() ? null : responseBody);
        } catch (RestClientException restClientException) {
            throw new WebhookDeliveryException("Failed to deliver webhook to " + host, null, restClientException);
        }
    }

    private static @Nullable String readBody(ClientHttpResponse clientHttpResponse) throws IOException {
        byte[] bodyBytes;

        try (InputStream inputStream = clientHttpResponse.getBody()) {
            bodyBytes = inputStream.readNBytes(MAX_BODY_BYTES);
        }

        if (bodyBytes.length == 0) {
            return null;
        }

        String body = new String(bodyBytes, StandardCharsets.UTF_8);

        if (body.length() <= MAX_BODY_CHARACTERS) {
            return body;
        }

        int end = MAX_BODY_CHARACTERS;

        if (Character.isHighSurrogate(body.charAt(end - 1))) {
            end--;
        }

        return body.substring(0, end) + "…";
    }

    private URI toUri(String url) {
        URI uri;

        try {
            uri = uriTemplateHandler.expand(url);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new InvalidWebhookUrlException("Webhook URL is not a valid URI", exception);
        }

        String scheme = uri.getScheme();

        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new InvalidWebhookUrlException("Webhook URL must use http or https", null);
        }

        if (uri.getHost() == null) {
            throw new InvalidWebhookUrlException("Webhook URL has no host", null);
        }

        return uri;
    }

    static String sign(String secret, String signedContent) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(signedContent.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException exception) {
            throw new IllegalStateException("Unable to compute webhook signature", exception);
        }
    }

    public record WebhookResponse(int statusCode, @Nullable String body) {
    }
}
