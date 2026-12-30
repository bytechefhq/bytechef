/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The two signatures Azure account keys make:
 * <a href="https://learn.microsoft.com/rest/api/batchservice/authenticate-requests-to-the-azure-batch-service">Shared
 * Key</a> for a call to the Batch service, and a
 * <a href="https://learn.microsoft.com/rest/api/storageservices/create-service-sas">service shared access signature</a>
 * for a blob or a container. The Azure client library for Batch had no stable release when this was written.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class AzureSignatures {

    private static final String BLOB_RESOURCE = "b";
    private static final String CONTAINER_RESOURCE = "c";
    private static final String STORAGE_VERSION = "2022-11-02";

    private AzureSignatures() {
    }

    /**
     * @param contentLength the body's length, or an empty string for a request without a body
     * @param ocpHeaders    the request's {@code ocp-} headers, {@code ocp-date} included, by lowercase name
     */
    static String batchAuthorization(
        String accountName, String accountKey, String method, URI uri, String contentLength, String contentType,
        SortedMap<String, String> ocpHeaders) {

        StringBuilder stringToSign = new StringBuilder();

        // Content-Encoding and -Language, then the length, Content-MD5, then the type, then Date, If-* and Range.
        stringToSign.append(method)
            .append("\n\n\n")
            .append(contentLength)
            .append("\n\n")
            .append(contentType)
            .append("\n\n\n\n\n\n\n");

        for (Map.Entry<String, String> entry : ocpHeaders.entrySet()) {
            stringToSign.append(entry.getKey())
                .append(':')
                .append(entry.getValue())
                .append('\n');
        }

        stringToSign.append('/')
            .append(accountName.toLowerCase(Locale.ROOT))
            .append(uri.getRawPath());

        for (Map.Entry<String, String> entry : queryParameters(uri).entrySet()) {
            stringToSign.append('\n')
                .append(entry.getKey())
                .append(':')
                .append(entry.getValue());
        }

        return "SharedKey " + accountName + ":" + sign(accountKey, stringToSign.toString());
    }

    static String blobSas(
        AzureConnectionSettings connectionSettings, String container, String blob, String permissions, Instant expiry) {

        return sas(connectionSettings, "/" + container + "/" + blob, BLOB_RESOURCE, permissions, expiry);
    }

    static String containerSas(
        AzureConnectionSettings connectionSettings, String container, String permissions, Instant expiry) {

        return sas(connectionSettings, "/" + container, CONTAINER_RESOURCE, permissions, expiry);
    }

    private static String sas(
        AzureConnectionSettings connectionSettings, String path, String resource, String permissions,
        Instant expiry) {

        String expiryText = expiry.truncatedTo(ChronoUnit.SECONDS)
            .toString();

        // The empty fields are the start time, the stored policy, the IP range, the protocol, the snapshot, the
        // encryption scope and the five response headers.
        String stringToSign = String.join(
            "\n", permissions, "", expiryText, "/blob/" + connectionSettings.storageAccountName() + path, "", "", "",
            STORAGE_VERSION, resource, "", "", "", "", "", "", "");

        return "sp=" + permissions + "&se=" + encode(expiryText) + "&sv=" + STORAGE_VERSION + "&sr=" + resource +
            "&sig=" + encode(sign(connectionSettings.storageAccountKey(), stringToSign));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static SortedMap<String, String> queryParameters(URI uri) {
        SortedMap<String, String> parameters = new TreeMap<>();

        String query = uri.getRawQuery();

        if (query == null) {
            return parameters;
        }

        for (String pair : query.split("&")) {
            int index = pair.indexOf('=');

            String name = URLDecoder.decode(pair.substring(0, index), StandardCharsets.UTF_8);

            parameters.put(
                name.toLowerCase(Locale.ROOT), URLDecoder.decode(pair.substring(index + 1), StandardCharsets.UTF_8));
        }

        return parameters;
    }

    private static String sign(String key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(
                new SecretKeySpec(
                    Base64.getDecoder()
                        .decode(key),
                    "HmacSHA256"));

            return Base64.getEncoder()
                .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is not available", exception);
        }
    }
}
