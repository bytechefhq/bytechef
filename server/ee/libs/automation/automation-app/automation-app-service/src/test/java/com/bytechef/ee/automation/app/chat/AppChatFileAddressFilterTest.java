/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatFileAddressFilterTest {

    private static final int MAX_HELD_LENGTH = 2048;

    @ParameterizedTest
    @ValueSource(strings = {
        "See https://bc.example/file-entries/abc123/content.",
        "See https://bc.example/file-entries/abc123/content",
        "See /file-entries/abc123/content, then go on",
        "![photo](https://bc.example/file-entries/abc123/content) and [b](HTTP://bc.example/file-entries/d4/content)",
        "/file-entries/abc.def...ghi... end", "xhttps://bc.example/file-entries/abc", "**/file-entries/abc**",
        "https://example.com/page and http://example.org", "https:/ /file-entries /file-entriez/", "/file-entries/",
        "", "h", "http", "/file-", "\uD83D\uDE00 https://bc.example/file-entries/a\uD83D\uDE00b \uD83D\uDE00"
    })
    void testAddressSplitOverTwoChunksIsReplaced(String text) {
        String expectedText = AppChatFileAddresses.replace(text);

        for (int index = 0; index <= text.length(); index++) {
            assertThat(filter(text.substring(0, index), text.substring(index))).isEqualTo(expectedText);
        }

        assertThat(filter(text.split(""))).isEqualTo(expectedText);
    }

    @Test
    void testAddressIsNeverGivenOutWhileItArrives() {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();
        StringBuilder sb = new StringBuilder();

        for (String character : "See https://bc.example/file-entries/secret/content now".split("")) {
            sb.append(appChatFileAddressFilter.accept(character));

            assertThat(sb).doesNotContain("https", "file-entries", "secret", "content");
        }

        assertThat(sb).hasToString("See [file] now");
    }

    @Test
    void testOrdinaryTextIsNotHeldBack() {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();

        assertThat(appChatFileAddressFilter.accept("Hello")).isEqualTo("Hello");
        assertThat(appChatFileAddressFilter.accept(" world")).isEqualTo(" world");
        assertThat(appChatFileAddressFilter.accept("x".repeat(5000))).hasSize(5000);
        assertThat(appChatFileAddressFilter.accept(" 1/2")).isEqualTo(" 1/2");
        assertThat(appChatFileAddressFilter.finish()).isEmpty();
    }

    @Test
    void testLongAddressOfAnotherSiteIsGivenOut() {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();
        String address = "https://example.com/" + "a".repeat(MAX_HELD_LENGTH);

        String givenText = appChatFileAddressFilter.accept(address);

        assertThat(givenText).isEqualTo(address);
        assertThat(appChatFileAddressFilter.accept("/file-entries/secret") + appChatFileAddressFilter.finish())
            .isEqualTo("[file]");
    }

    @Test
    void testEndlessAddressKeepsNoMemory() {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();

        appChatFileAddressFilter.accept("/file-entries/");

        for (int count = 0; count < 100; count++) {
            assertThat(appChatFileAddressFilter.accept("a.".repeat(1000))).isEmpty();
            assertThat(appChatFileAddressFilter.getHeldLength()).isLessThanOrEqualTo(MAX_HELD_LENGTH);
        }

        assertThat(appChatFileAddressFilter.accept(" end")).isEqualTo(". end");
    }

    @Test
    void testHalfACharacterWaitsForItsOtherHalf() {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();

        assertThat(appChatFileAddressFilter.accept("a\uD83D")).isEqualTo("a");
        assertThat(appChatFileAddressFilter.accept("\uDE00b")).isEqualTo("\uD83D\uDE00b");
    }

    private static String filter(String... chunks) {
        AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();
        StringBuilder sb = new StringBuilder();

        for (String chunk : chunks) {
            sb.append(appChatFileAddressFilter.accept(chunk));
        }

        sb.append(appChatFileAddressFilter.finish());

        return sb.toString();
    }
}
