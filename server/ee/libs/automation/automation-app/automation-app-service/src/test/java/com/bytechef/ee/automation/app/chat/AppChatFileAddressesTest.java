/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.file.storage.domain.FileEntry;
import java.time.Duration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatFileAddressesTest {

    private static final FileEntry FILE_ENTRY = new FileEntry(
        "report.pdf", "pdf", "application/pdf", "jdbc://files/42");

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        See https://bc.example/file-entries/%s/content.    | See [file].
        [Report](https://bc.example/file-entries/%s/content) | [Report]([file])
        <http://localhost:9555/file-entries/%s/content>    | <[file]>
        /file-entries/%s/content                           | [file]
        **HTTPS://bc.example/a/b/file-entries/%s/content?x=1** | **[file]**
        "https://bc.example/file-entries/%s/content" and /file-entries/%s | "[file]" and [file]
        """)
    void testAddressOfAFileIsReplaced(String text, String expectedText) {
        String fileText = text.replace("%s", FILE_ENTRY.toId());

        assertThat(AppChatFileAddresses.replace(fileText)).isEqualTo(expectedText);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "Hello", "https://example.com/files/1", "file-entries", "Read the file-entries/ folder"
    })
    void testOtherTextStays(String text) {
        assertThat(AppChatFileAddresses.replace(text)).isEqualTo(text);
    }

    @Test
    void testLongTextIsReplacedInTime() {
        String text = ("a".repeat(500) + "/file-entries/").repeat(400);

        Assertions.assertTimeoutPreemptively(
            Duration.ofSeconds(10),
            () -> assertThat(AppChatFileAddresses.replace(text)).doesNotContain("/file-entries"));
    }
}
