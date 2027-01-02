/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.cert.X509Certificate;
import javax.security.auth.x500.X500Principal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SamlCertificateUtilsTest {

    private static final String CERTIFICATE = """
        -----BEGIN CERTIFICATE-----
        MIIBczCCARmgAwIBAgIUXjB/h4uH6AdZtn0BoIf8XQ/OqIcwCgYIKoZIzj0EAwIw
        DjEMMAoGA1UEAwwDaWRwMCAXDTI2MTIzMTE1MTAyNVoYDzIxMjYxMjA3MTUxMDI1
        WjAOMQwwCgYDVQQDDANpZHAwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAATXe2+W
        Ds9wZ6HbduETNQTuNE6RXzbN6uFjrWv+IOKUdibf1t8acisqhg/VoxF/vS/pnygF
        Nyp9SvFmPZmHeiE5o1MwUTAdBgNVHQ4EFgQUWs1vWVfLKC+hHwqGX15bywvjPecw
        HwYDVR0jBBgwFoAUWs1vWVfLKC+hHwqGX15bywvjPecwDwYDVR0TAQH/BAUwAwEB
        /zAKBggqhkjOPQQDAgNIADBFAiEAqayeHP8pb1YzPckl3diA1i7Y8E8BO0fEoRCy
        W9lRMqYCIGJsR/WMQHpFGVmNGG2fRda9xpR4aZSlUrDtEE2SNg+D
        -----END CERTIFICATE-----
        """;

    @Test
    void testParseReadsAPemCertificate() {
        assertThat(getSubject(CERTIFICATE)).isEqualTo("CN=idp");
        assertThat(getSubject("\n  " + CERTIFICATE.replace("\n", "\r\n") + "  \n")).isEqualTo("CN=idp");
    }

    @Test
    void testParseReadsACertificateWithoutPemLines() {
        String encodedCertificate = CERTIFICATE.replace("-----BEGIN CERTIFICATE-----", "")
            .replace("-----END CERTIFICATE-----", "");

        assertThat(getSubject(encodedCertificate)).isEqualTo("CN=idp");
        assertThat(getSubject(encodedCertificate.replace("\n", ""))).isEqualTo("CN=idp");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "certificate", "-----BEGIN CERTIFICATE-----", "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----"
    })
    void testParseRefusesAnythingElse(String signingCertificate) {
        assertThatThrownBy(() -> SamlCertificateUtils.parse(signingCertificate))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("signingCertificate");
    }

    @Test
    void testParseRefusesSeveralCertificates() {
        assertThatThrownBy(() -> SamlCertificateUtils.parse(CERTIFICATE + CERTIFICATE))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("signingCertificate must contain exactly one X.509 certificate");
    }

    private static String getSubject(String signingCertificate) {
        X509Certificate certificate = SamlCertificateUtils.parse(signingCertificate);

        X500Principal subject = certificate.getSubjectX500Principal();

        return subject.getName();
    }
}
