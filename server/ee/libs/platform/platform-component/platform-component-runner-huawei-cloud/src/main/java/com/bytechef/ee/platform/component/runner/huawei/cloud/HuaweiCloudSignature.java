/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Huawei Cloud's <a href="https://support.huaweicloud.com/intl/en-us/devg-apisign/api-sign-algorithm-001.html">request
 * signature</a>.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class HuaweiCloudSignature {

    static final String DATE_HEADER = "x-sdk-date";

    private static final String ALGORITHM = "SDK-HMAC-SHA256";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(ZoneOffset.UTC);

    private HuaweiCloudSignature() {
    }

    static String date(Instant instant) {
        return DATE_FORMATTER.format(instant);
    }

    /**
     * The headers that every request signs, by lowercase name.
     */
    static SortedMap<String, String> headers(URI uri, String date, String contentType) {
        SortedMap<String, String> headers = new TreeMap<>();

        headers.put("content-type", contentType);
        headers.put("host", uri.getPort() < 0 ? uri.getHost() : uri.getHost() + ":" + uri.getPort());
        headers.put(DATE_HEADER, date);

        return headers;
    }

    /**
     * @param uri     the address, whose query is already encoded
     * @param headers the headers to sign by lowercase name, {@code x-sdk-date} included
     */
    static String authorization(
        String accessKeyId, String secretAccessKey, String method, URI uri, SortedMap<String, String> headers,
        byte[] body) {

        String signedHeaders = String.join(";", headers.keySet());
        String canonicalRequest = canonicalRequest(method, uri, headers, body);

        String stringToSign = String.join(
            "\n", ALGORITHM, headers.get(DATE_HEADER), sha256(canonicalRequest.getBytes(StandardCharsets.UTF_8)));

        return "%s Access=%s, SignedHeaders=%s, Signature=%s".formatted(
            ALGORITHM, accessKeyId, signedHeaders, hmac(secretAccessKey, stringToSign));
    }

    static String canonicalRequest(String method, URI uri, SortedMap<String, String> headers, byte[] body) {
        String canonicalHeaders = headers.entrySet()
            .stream()
            .map(entry -> entry.getKey() + ":" + entry.getValue() + "\n")
            .collect(Collectors.joining());

        return String.join(
            "\n", method, canonicalPath(uri), canonicalQuery(uri), canonicalHeaders,
            String.join(";", headers.keySet()), sha256(body));
    }

    static String sha256(byte[] bytes) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            return hex(messageDigest.digest(bytes));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static String canonicalPath(URI uri) {
        String path = uri.getRawPath();

        return path.endsWith("/") ? path : path + "/";
    }

    private static String canonicalQuery(URI uri) {
        String query = uri.getRawQuery();

        return query == null ? "" : Arrays.stream(query.split("&"))
            .sorted()
            .collect(Collectors.joining("&"));
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of()
            .formatHex(bytes);
    }

    private static String hmac(String key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            return hex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is not available", exception);
        }
    }
}
