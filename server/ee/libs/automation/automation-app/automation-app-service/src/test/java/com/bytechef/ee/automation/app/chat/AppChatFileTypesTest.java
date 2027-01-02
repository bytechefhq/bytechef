/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatFileTypesTest {

    private static final byte[] JPEG = {
        (byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0
    };
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0
    };

    @Test
    void testContentDecidesAboutPictures() {
        assertThat(AppChatFileTypes.getType("a.txt", JPEG)).isEqualTo(AppConversationFileType.JPEG);
        assertThat(AppChatFileTypes.getType("a.jpg", PNG)).isEqualTo(AppConversationFileType.PNG);
    }

    @ParameterizedTest
    @CsvSource({
        "a.txt,TEXT", "A.TXT,TEXT", "read.me.md,TEXT", "a.csv,CSV"
    })
    void testNameDecidesAboutText(String name, AppConversationFileType type) {
        assertThat(AppChatFileTypes.getType(name, "čaj;1".getBytes(StandardCharsets.UTF_8))).isEqualTo(type);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a.pdf", "a.png", "a.svg", "a.html", "txt", "a"
    })
    void testOtherFilesAreRefused(String name) {
        assertRefused(name, "text".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void testTextInAnotherEncodingIsRefused() {
        assertRefused("a.txt", "text".getBytes(StandardCharsets.UTF_16));
        assertRefused("a.csv", "text".getBytes(StandardCharsets.UTF_16LE));
        assertRefused("a.txt", new byte[] {
            (byte) 0xe8
        });
    }

    @Test
    void testNamesAreSafe() {
        assertThat(AppChatFileTypes.toSafeName("../a/b.txt", AppConversationFileType.TEXT)).isEqualTo("b.txt");
        assertThat(AppChatFileTypes.toSafeName("c:\\a\\b.csv", AppConversationFileType.CSV)).isEqualTo("b.csv");
        assertThat(AppChatFileTypes.toSafeName("a\r\nb\u202e.jpeg", AppConversationFileType.JPEG))
            .isEqualTo("ab.jpeg");
        assertThat(AppChatFileTypes.toSafeName("a.txt", AppConversationFileType.PNG)).isEqualTo("a.txt.png");
        assertThat(AppChatFileTypes.toSafeName(".png", AppConversationFileType.PNG)).isEqualTo("file.png");
        assertThat(AppChatFileTypes.toSafeName("ž".repeat(400) + ".md", AppConversationFileType.TEXT))
            .hasSize(255)
            .endsWith("ž.md");
    }

    private static void assertRefused(String name, byte[] content) {
        assertThatThrownBy(() -> AppChatFileTypes.getType(name, content))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CHAT_FILE_TYPE_NOT_SUPPORTED.getErrorKey()));
    }
}
