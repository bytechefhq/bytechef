/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.google.auth.ServiceAccountSigner;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.stream.Collectors;

/**
 * Signs Cloud Storage URLs with the V4 process,
 * <a href="https://docs.cloud.google.com/storage/docs/access-control/signing-urls-manually">Signing URLs manually</a>.
 * The storage API client this module uses cannot sign, and the client library that can brings in gRPC.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class GoogleCloudStorageUrlSigner {

    static final Duration MAX_VALIDITY = Duration.ofDays(7);

    private static final String ALGORITHM = "GOOG4-RSA-SHA256";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd")
        .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(ZoneOffset.UTC);
    private static final String HOST = "storage.googleapis.com";

    private final Clock clock;
    private final ServiceAccountSigner serviceAccountSigner;

    GoogleCloudStorageUrlSigner(ServiceAccountSigner serviceAccountSigner, Clock clock) {
        this.serviceAccountSigner = serviceAccountSigner;
        this.clock = clock;
    }

    String sign(String method, String bucket, String object, Duration validity) {
        if (validity.compareTo(MAX_VALIDITY) > 0) {
            throw new IllegalArgumentException("A signed Cloud Storage URL is valid for at most 7 days");
        }

        Instant now = clock.instant();

        String timestamp = TIMESTAMP_FORMATTER.format(now);
        String credentialScope = DATE_FORMATTER.format(now) + "/auto/storage/goog4_request";

        String path = "/" + encode(bucket) + "/" + Arrays.stream(object.split("/", -1))
            .map(GoogleCloudStorageUrlSigner::encode)
            .collect(Collectors.joining("/"));

        String query = "X-Goog-Algorithm=" + ALGORITHM +
            "&X-Goog-Credential=" + encode(serviceAccountSigner.getAccount() + "/" + credentialScope) +
            "&X-Goog-Date=" + timestamp +
            "&X-Goog-Expires=" + validity.toSeconds() +
            "&X-Goog-SignedHeaders=host";

        String canonicalRequest = String.join(
            "\n", method, path, query, "host:" + HOST, "", "host", "UNSIGNED-PAYLOAD");

        String stringToSign = String.join("\n", ALGORITHM, timestamp, credentialScope, sha256Hex(canonicalRequest));

        byte[] signature = serviceAccountSigner.sign(stringToSign.getBytes(StandardCharsets.UTF_8));

        return "https://" + HOST + path + "?" + query + "&X-Goog-Signature=" + HexFormat.of()
            .formatHex(signature);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~");
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            return HexFormat.of()
                .formatHex(messageDigest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
