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

package com.bytechef.platform.user.util;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class UserIdentifierUtils {

    private static final String CAPITAL_DOTTED_I = "\u0130";
    private static final String CAPITAL_SHARP_S = "\u1E9E";
    private static final String SMALL_DOTTED_I = "i\u0307";
    private static final String SMALL_SHARP_S = "\u00DF";

    private UserIdentifierUtils() {
    }

    public static boolean isSame(@Nullable String firstIdentifier, @Nullable String secondIdentifier) {
        if (firstIdentifier == null || secondIdentifier == null) {
            return false;
        }

        String firstLowerCase = normalize(firstIdentifier);
        String firstUpperCase = toUpperCase(firstIdentifier);

        return firstLowerCase.equals(normalize(secondIdentifier)) &&
            firstUpperCase.equals(toUpperCase(secondIdentifier));
    }

    public static String normalize(String identifier) {
        return identifier.toLowerCase(Locale.ROOT);
    }

    private static String toUpperCase(String identifier) {
        String foldedIdentifier = identifier.replace(CAPITAL_DOTTED_I, SMALL_DOTTED_I)
            .replace(CAPITAL_SHARP_S, SMALL_SHARP_S);

        return foldedIdentifier.toUpperCase(Locale.ROOT);
    }
}
