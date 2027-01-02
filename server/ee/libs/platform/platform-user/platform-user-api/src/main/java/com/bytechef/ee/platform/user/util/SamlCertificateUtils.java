/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collection;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class SamlCertificateUtils {

    private static final String BEGIN_CERTIFICATE = "-----BEGIN CERTIFICATE-----";
    private static final String END_CERTIFICATE = "-----END CERTIFICATE-----";

    private SamlCertificateUtils() {
    }

    public static X509Certificate parse(String signingCertificate) {
        String pem = signingCertificate.strip();

        if (!pem.contains(BEGIN_CERTIFICATE)) {
            pem = BEGIN_CERTIFICATE + "\n" + pem + "\n" + END_CERTIFICATE;
        }

        InputStream inputStream = new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII));

        try {
            CertificateFactory certificateFactory = CertificateFactory.getInstance("X.509");

            Collection<?> certificates = certificateFactory.generateCertificates(inputStream);

            if (certificates.size() == 1) {
                return (X509Certificate) certificates.iterator()
                    .next();
            }
        } catch (CertificateException certificateException) {
            throw new IllegalArgumentException(
                "signingCertificate is not a valid X.509 certificate", certificateException);
        }

        throw new IllegalArgumentException("signingCertificate must contain exactly one X.509 certificate");
    }
}
