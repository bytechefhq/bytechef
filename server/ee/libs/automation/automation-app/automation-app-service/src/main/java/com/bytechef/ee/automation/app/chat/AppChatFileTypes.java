/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppChatFileTypes {

    private static final byte[] JPEG_START = {
        (byte) 0xff, (byte) 0xd8, (byte) 0xff
    };
    private static final int MAX_NAME_LENGTH = 255;
    private static final byte[] PNG_START = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'
    };

    private static final Map<AppConversationFileType, List<String>> EXTENSIONS = Map.of(
        AppConversationFileType.JPEG, List.of("jpg", "jpeg"),
        AppConversationFileType.PNG, List.of("png"),
        AppConversationFileType.TEXT, List.of("txt", "md"),
        AppConversationFileType.CSV, List.of("csv"));

    private AppChatFileTypes() {
    }

    public static AppConversationFileType getType(String name, byte[] content) {
        if (startsWith(content, JPEG_START)) {
            return AppConversationFileType.JPEG;
        }

        if (startsWith(content, PNG_START)) {
            return AppConversationFileType.PNG;
        }

        for (AppConversationFileType type : List.of(AppConversationFileType.TEXT, AppConversationFileType.CSV)) {
            if (hasExtension(name, type)) {
                checkText(content);

                return type;
            }
        }

        throw newNotSupportedException("Only JPEG and PNG pictures, text files and CSV files can be sent");
    }

    public static String toSafeName(String name, AppConversationFileType type) {
        String safeName = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);

        safeName = StringUtils.normalizeSpace(safeName.replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}\\p{Cs}]", ""));

        String extension = type.getExtension();

        if (hasExtension(safeName, type)) {
            extension = getExtension(safeName);
            safeName = safeName.substring(0, safeName.length() - extension.length() - 1);
        }

        if (safeName.isBlank()) {
            safeName = "file";
        }

        int maxLength = MAX_NAME_LENGTH - extension.length() - 1;

        if (safeName.length() > maxLength) {
            boolean cutsPair = Character.isHighSurrogate(safeName.charAt(maxLength - 1));

            safeName = safeName.substring(0, cutsPair ? maxLength - 1 : maxLength);
        }

        return safeName + "." + extension;
    }

    private static void checkText(byte[] content) {
        for (byte value : content) {
            if (value == 0) {
                throw newNotTextException();
            }
        }

        try {
            StandardCharsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(content));
        } catch (CharacterCodingException characterCodingException) {
            throw newNotTextException();
        }
    }

    private static String getExtension(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static boolean hasExtension(String name, AppConversationFileType type) {
        String extension = getExtension(name);
        List<String> extensions = EXTENSIONS.getOrDefault(type, List.of());

        return name.indexOf('.') >= 0 && extensions.contains(extension.toLowerCase(Locale.ROOT));
    }

    private static ConfigurationException newNotSupportedException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_CHAT_FILE_TYPE_NOT_SUPPORTED);
    }

    private static ConfigurationException newNotTextException() {
        return newNotSupportedException("The file is not saved as UTF-8 text");
    }

    private static boolean startsWith(byte[] content, byte[] start) {
        if (content.length < start.length) {
            return false;
        }

        for (int i = 0; i < start.length; i++) {
            if (content[i] != start[i]) {
                return false;
            }
        }

        return true;
    }
}
