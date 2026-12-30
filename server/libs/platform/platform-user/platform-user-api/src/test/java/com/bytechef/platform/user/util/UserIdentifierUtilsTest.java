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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class UserIdentifierUtilsTest {

    @Test
    void testIsSameIgnoresOrdinaryCaseDifferences() {
        assertThat(UserIdentifierUtils.isSame("Ada@Example.com", "ada@example.COM")).isTrue();
        assertThat(UserIdentifierUtils.isSame("J\u00D6RG@example.com", "j\u00F6rg@example.com")).isTrue();
        assertThat(UserIdentifierUtils.isSame("ada@example.com", "ada@example.org")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "s\u0131kster", "\u017Fikster", "si\u212Aster", "s\u0130kster"
    })
    void testIsSameRejectsLookAlikeCharactersInBothDirections(String lookAlike) {
        assertThat(UserIdentifierUtils.isSame("sikster", lookAlike)).isFalse();
        assertThat(UserIdentifierUtils.isSame(lookAlike, "sikster")).isFalse();
        assertThat(UserIdentifierUtils.isSame("SIKSTER", lookAlike)).isFalse();
        assertThat(UserIdentifierUtils.isSame(lookAlike, lookAlike)).isTrue();
    }

    @Test
    void testIsSameMatchesBothCasesOfTheSharpS() {
        assertThat(UserIdentifierUtils.isSame("gro\u00DF@example.com", "GRO\u1E9E@EXAMPLE.COM")).isTrue();
        assertThat(UserIdentifierUtils.isSame("GRO\u1E9E@EXAMPLE.COM", "gro\u00DF@example.com")).isTrue();
        assertThat(UserIdentifierUtils.isSame("gross@example.com", "gro\u00DF@example.com")).isFalse();
        assertThat(UserIdentifierUtils.isSame("GROSS@EXAMPLE.COM", "GRO\u1E9E@EXAMPLE.COM")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\u0130brahim", "GRO\u1E9E", "\u017Fister", "s\u0131ster", "Ada", "\u00D6mer", "\u039F\u0394\u039F\u03A3"
    })
    void testIsSameMatchesTheTypedAndTheStoredForm(String typedIdentifier) {
        String storedIdentifier = UserIdentifierUtils.normalize(typedIdentifier);

        assertThat(UserIdentifierUtils.isSame(storedIdentifier, typedIdentifier)).isTrue();
        assertThat(UserIdentifierUtils.isSame(typedIdentifier, storedIdentifier)).isTrue();
    }

    @Test
    void testIsSameKeepsTheDottedIApartFromThePlainI() {
        assertThat(UserIdentifierUtils.isSame("ibrahim", "\u0130brahim")).isFalse();
        assertThat(UserIdentifierUtils.isSame("IBRAHIM", "\u0130brahim")).isFalse();
        assertThat(UserIdentifierUtils.isSame("\u0131brahim", "\u0130brahim")).isFalse();
    }

    @Test
    void testIsSameNeverMatchesNull() {
        assertThat(UserIdentifierUtils.isSame(null, null)).isFalse();
        assertThat(UserIdentifierUtils.isSame("ada", null)).isFalse();
        assertThat(UserIdentifierUtils.isSame(null, "ada")).isFalse();
    }
}
