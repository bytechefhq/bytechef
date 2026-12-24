/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.SortedMap;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 * @version ee
 */
class HuaweiCloudSignatureTest {

    private static final URI ADDRESS = URI.create(
        "https://service.region.example.com/v1/77b6a44cba5143ab91d13ab9a8ff44fd/vpcs" +
            "?marker=13551d6b-755d-4757-b956-536f674975c0&limit=2");

    /**
     * The example of Huawei Cloud's signing guide, which gives the request's hash but not the key it signs with.
     */
    @Test
    void testTheCanonicalRequestIsTheOneOfTheGuide() {
        String canonicalRequest = HuaweiCloudSignature.canonicalRequest("GET", ADDRESS, headers(), new byte[0]);

        assertThat(HuaweiCloudSignature.sha256(canonicalRequest.getBytes(StandardCharsets.UTF_8)))
            .isEqualTo("b25362e603ee30f4f25e7858e8a7160fd36e803bb2dfe206278659d71a9bcd7a");
    }

    /**
     * The signature was computed apart from this code, from the hash above.
     */
    @Test
    void testAuthorization() {
        assertThat(
            HuaweiCloudSignature.authorization("ak", "sk", "GET", ADDRESS, headers(), new byte[0]))
                .isEqualTo(
                    "SDK-HMAC-SHA256 Access=ak, SignedHeaders=content-type;host;x-sdk-date, " +
                        "Signature=6514d2ca5bb90bf684af5aafa3cc466e1fb46bb5a6de138d2bf77ac246053962");
    }

    private static SortedMap<String, String> headers() {
        String date = HuaweiCloudSignature.date(Instant.parse("2019-11-15T03:36:55Z"));

        return HuaweiCloudSignature.headers(ADDRESS, date, "application/json");
    }
}
