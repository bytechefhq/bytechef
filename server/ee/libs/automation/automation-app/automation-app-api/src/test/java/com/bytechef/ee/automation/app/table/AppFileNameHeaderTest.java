/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFileNameHeaderTest {

    @ParameterizedTest
    @CsvSource({
        "photo.png, photo.png", "my%20photo.png, my photo.png", "a+b.png, a+b.png", "%C5%BDaba.png, \u017daba.png",
        "%f0%9f%90%b1.png, \ud83d\udc31.png", "100%25.png, 100%.png", "ann%E2%80%AEgnp.exe, ann\u202egnp.exe",
        "..%2F..%2Fa%22b%0D%0AX%3A%20y.html, '../../a\"b\r\nX: y.html'"
    })
    void testReadsAPercentEncodedName(String value, String name) {
        assertThat(AppFileNameHeader.read(value)).isEqualTo(name);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ", "my photo.png", "a\tb", "\u017daba.png", "\u00c5\u00bdaba.png", "a%", "a%2", "a%2G", "a%-1", "a%+1",
        "%C5", "%C5aba", "%BD", "%C0%AF", "%ED%A0%80", "%F4%90%80%80", "%u017D"
    })
    void testRefusesAMissingOrBrokenName(@Nullable String value) {
        assertRefused(value);
    }

    @Test
    void testRefusesMoreThan4096Characters() {
        String longestValue = "a".repeat(4096);

        assertThat(AppFileNameHeader.read(longestValue)).isEqualTo(longestValue);

        assertRefused(longestValue + "a");
    }

    private static void assertRefused(@Nullable String value) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> AppFileNameHeader.read(value))
            .withMessage("The name of the file is missing or not valid")
            .withNoCause()
            .satisfies(
                exception -> assertThat(exception.getErrorKey()).isEqualTo(
                    AppErrorType.APP_FILE_NAME_INVALID.getErrorKey()));
    }
}
