/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppFileNameHeader {

    public static final String NAME = "X-ByteChef-File-Name";

    private static final int MAX_LENGTH = 4096;

    private AppFileNameHeader() {
    }

    public static String read(@Nullable String value) {
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
            throw newInvalidException();
        }

        CharsetDecoder charsetDecoder = StandardCharsets.UTF_8.newDecoder();

        try {
            CharBuffer charBuffer = charsetDecoder.decode(ByteBuffer.wrap(decodePercents(value)));

            return charBuffer.toString();
        } catch (CharacterCodingException characterCodingException) {
            throw newInvalidException();
        }
    }

    private static byte[] decodePercents(String value) {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(value.length());
        int index = 0;

        while (index < value.length()) {
            char character = value.charAt(index);

            if (character == '%') {
                byteArrayOutputStream.write(16 * readHexDigit(value, index + 1) + readHexDigit(value, index + 2));

                index += 3;
            } else if (character > ' ' && character < 0x7f) {
                byteArrayOutputStream.write(character);

                index++;
            } else {
                throw newInvalidException();
            }
        }

        return byteArrayOutputStream.toByteArray();
    }

    private static ConfigurationException newInvalidException() {
        return new ConfigurationException(
            "The name of the file is missing or not valid", AppErrorType.APP_FILE_NAME_INVALID);
    }

    private static int readHexDigit(String value, int index) {
        char character = index < value.length() ? value.charAt(index) : ' ';

        if (character > 0x7f || Character.digit(character, 16) < 0) {
            throw newInvalidException();
        }

        return Character.digit(character, 16);
    }
}
