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

import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public final class DataTableFileNames {

    private static final String DEFAULT_NAME = "file";
    private static final int MAX_LENGTH = 255;

    private static final Pattern EMPTY_LOOKING_NAME_PATTERN = Pattern.compile(
        "[.\\p{Z}\\x{200C}\\x{200D}\\x{3164}]*");
    private static final Pattern FORBIDDEN_CHARACTERS_PATTERN = Pattern.compile(
        "[/\\\\\"\\p{Cc}\\p{Cs}\\x{00AD}\\x{061C}\\x{200B}\\x{200E}\\x{200F}\\x{202A}-\\x{202E}\\x{2060}" +
            "\\x{2066}-\\x{2069}\\x{FEFF}]");
    private static final Pattern LEADING_CHARACTERS_PATTERN = Pattern.compile("^[.\\p{Z}\\x{200C}\\x{200D}]+");

    private DataTableFileNames() {
    }

    public static String clean(String name) {
        Matcher forbiddenCharactersMatcher = FORBIDDEN_CHARACTERS_PATTERN.matcher(name);

        String normalizedName = Normalizer.normalize(forbiddenCharactersMatcher.replaceAll(""), Normalizer.Form.NFC);

        Matcher leadingCharactersMatcher = LEADING_CHARACTERS_PATTERN.matcher(normalizedName);

        String cleanName = leadingCharactersMatcher.replaceFirst("");

        Matcher emptyLookingNameMatcher = EMPTY_LOOKING_NAME_PATTERN.matcher(cleanName);

        if (emptyLookingNameMatcher.matches()) {
            return DEFAULT_NAME;
        }

        if (cleanName.length() > MAX_LENGTH) {
            throw new DataTableException(
                "The name of the file is longer than " + MAX_LENGTH + " characters",
                DataTableErrorType.FILE_NAME_INVALID);
        }

        return cleanName;
    }
}
