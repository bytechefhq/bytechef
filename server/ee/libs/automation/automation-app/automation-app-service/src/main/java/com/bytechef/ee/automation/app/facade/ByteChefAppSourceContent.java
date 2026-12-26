/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppSourceContent {

    private static final int MAX_SOURCE_BYTES = 262144;

    private final byte[] bytes;
    private final String sha256;

    private ByteChefAppSourceContent(byte[] bytes) {
        this.bytes = bytes;
        this.sha256 = toSha256(bytes);
    }

    static void checkSize(long sizeBytes) {
        if (isTooLarge(sizeBytes)) {
            throw new ConfigurationException(
                "The source of an app can have at most %d bytes".formatted(MAX_SOURCE_BYTES),
                AppErrorType.SOURCE_TOO_LARGE);
        }
    }

    static boolean isTooLarge(long sizeBytes) {
        return sizeBytes > MAX_SOURCE_BYTES;
    }

    static ByteChefAppSourceContent read(InputStream inputStream) {
        try (InputStream closeableInputStream = inputStream) {
            return new ByteChefAppSourceContent(closeableInputStream.readNBytes(MAX_SOURCE_BYTES + 1));
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    void checkValid() {
        toText();
    }

    byte[] getBytes() {
        return bytes.clone();
    }

    String getSha256() {
        return sha256;
    }

    boolean hasSha256(String expectedSha256) {
        return MessageDigest.isEqual(
            sha256.getBytes(StandardCharsets.UTF_8), expectedSha256.getBytes(StandardCharsets.UTF_8));
    }

    String toText() {
        checkSize(bytes.length);

        CharsetDecoder charsetDecoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);

        try {
            CharBuffer charBuffer = charsetDecoder.decode(ByteBuffer.wrap(bytes));

            return charBuffer.toString();
        } catch (CharacterCodingException characterCodingException) {
            throw new ConfigurationException(
                "The source of an app must be valid UTF-8 text", characterCodingException,
                AppErrorType.SOURCE_INVALID);
        }
    }

    private static String toSha256(byte[] bytes) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(bytes));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }
}
