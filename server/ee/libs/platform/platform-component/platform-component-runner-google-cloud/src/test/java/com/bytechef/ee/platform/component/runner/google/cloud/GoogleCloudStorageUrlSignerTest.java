/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.auth.ServiceAccountSigner;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 * @version ee
 */
class GoogleCloudStorageUrlSignerTest {

    private final AtomicReference<String> signed = new AtomicReference<>();
    private final GoogleCloudStorageUrlSigner urlSigner = new GoogleCloudStorageUrlSigner(
        new ServiceAccountSigner() {

            @Override
            public String getAccount() {
                return "test-iam-credentials@dummy-project-id.iam.gserviceaccount.com";
            }

            @Override
            public byte[] sign(byte[] toSign) {
                signed.set(new String(toSign, StandardCharsets.UTF_8));

                return new byte[] {
                    1, (byte) 0xab
                };
            }
        }, Clock.fixed(Instant.parse("2019-02-01T09:00:00Z"), ZoneOffset.UTC));

    /**
     * The request of the "Simple GET" case of Google's conformance tests for V4 signatures, with the hash it expects.
     */
    @Test
    void testSignMatchesGooglesConformanceCase() {
        String url = urlSigner.sign("GET", "test-bucket", "test-object", Duration.ofSeconds(10));

        assertThat(url).isEqualTo(
            "https://storage.googleapis.com/test-bucket/test-object?X-Goog-Algorithm=GOOG4-RSA-SHA256" +
                "&X-Goog-Credential=test-iam-credentials%40dummy-project-id.iam.gserviceaccount.com%2F20190201%2F" +
                "auto%2Fstorage%2Fgoog4_request&X-Goog-Date=20190201T090000Z&X-Goog-Expires=10" +
                "&X-Goog-SignedHeaders=host&X-Goog-Signature=01ab");
        assertThat(signed.get()).isEqualTo(
            "GOOG4-RSA-SHA256\n20190201T090000Z\n20190201/auto/storage/goog4_request\n00e2fb794ea93d7adb703edaebdd509821fcc7d4f1a79ac5c8d2b394df109320");
    }

    @Test
    void testSignKeepsTheSlashesOfAnObjectAndEncodesTheRest() {
        assertThat(urlSigner.sign("PUT", "b-1", "bytechef/a b/~*.tar", Duration.ofMinutes(1)))
            .startsWith("https://storage.googleapis.com/b-1/bytechef/a%20b/~%2A.tar?");
    }

    @Test
    void testSignRejectsAValidityGoogleWouldReject() {
        assertThatThrownBy(() -> urlSigner.sign("GET", "b-1", "o", Duration.ofDays(8)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("7 days");
    }
}
