/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.data.table.file.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
class DataTableFileNamesTest {

    @ParameterizedTest
    @MethodSource("names")
    void testClean(String name, String expectedName) {
        assertThat(DataTableFileNames.clean(name)).isEqualTo(expectedName);
    }

    @Test
    void testCleanLimitsTheLengthOfTheCleanName() {
        String longestName = "a".repeat(255);

        assertThat(DataTableFileNames.clean(longestName)).isEqualTo(longestName);
        assertThat(DataTableFileNames.clean("../" + longestName + "\"")).isEqualTo(longestName);
        assertThat(DataTableFileNames.clean("Z\u030C".repeat(255))).isEqualTo("\u017D".repeat(255));

        assertThatThrownBy(() -> DataTableFileNames.clean("a".repeat(256)))
            .isInstanceOf(DataTableException.class)
            .hasMessage("The name of the file is longer than 255 characters")
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.FILE_NAME_INVALID);
    }

    private static Stream<Arguments> names() {
        return Stream.of(
            Arguments.of("cat.png", "cat.png"),
            Arguments.of("my cat (2).tar.gz", "my cat (2).tar.gz"),
            Arguments.of("a/b/c.png", "abc.png"),
            Arguments.of("C:\\photos\\cat.png", "C:photoscat.png"),
            Arguments.of("a\"b\".png", "ab.png"),
            Arguments.of("a\u0000b\tc\r\nd\u001F\u007F.png", "abcd.png"),
            Arguments.of("a\u0080b\u0085c\u009F.png", "abc.png"),
            Arguments.of("a\u061Cb\u200Ec\u200Fd.png", "abcd.png"),
            Arguments.of("a\u202Ab\u202Bc\u202Cd\u202De\u202Ef.png", "abcdef.png"),
            Arguments.of("a\u2066b\u2067c\u2068d\u2069e.png", "abcde.png"),
            Arguments.of("ann\u202Egnp.exe", "anngnp.exe"),
            Arguments.of("../../a\"b\r\nX: y.html", "abX: y.html"),
            Arguments.of(".htaccess", "htaccess"),
            Arguments.of(" . ..\u00A0\u3000cat.png", "cat.png"),
            Arguments.of("\u202E.\r.cat.png", "cat.png"),
            Arguments.of("\u200D.htaccess", "htaccess"),
            Arguments.of(".\u200C .\u200Dcat.png", "cat.png"),
            Arguments.of("Z\u030Caba.png", "\u017Daba.png"),
            Arguments.of("Z\u202E\u030Caba.png", "\u017Daba.png"),
            Arguments.of("\uD83D\uDC08.png", "\uD83D\uDC08.png"),
            Arguments.of("c\u00ADa\u200Bt\u2060.\uFEFFpng", "cat.png"),
            Arguments.of("a\uD83Db\uDC08c.png", "abc.png"),
            Arguments.of("\uD83D\u202E\uDC08.png", "png"),
            Arguments.of(
                "\uD83D\uDC69\u200D\uD83D\uDCBB.png", "\uD83D\uDC69\u200D\uD83D\uDCBB.png"),
            Arguments.of("a\u200Cb.png", "a\u200Cb.png"),
            Arguments.of("a\u3164b.png", "a\u3164b.png"),
            Arguments.of("\u00AD\u200B\u2060\uFEFF", "file"),
            Arguments.of("\uD83D", "file"),
            Arguments.of("\u3164", "file"),
            Arguments.of(" \u3164\u200B \u3164", "file"),
            Arguments.of("\u200C\u200D", "file"),
            Arguments.of("...", "file"),
            Arguments.of("", "file"),
            Arguments.of(" \t ", "file"),
            Arguments.of("\"/\\\"", "file"));
    }
}
