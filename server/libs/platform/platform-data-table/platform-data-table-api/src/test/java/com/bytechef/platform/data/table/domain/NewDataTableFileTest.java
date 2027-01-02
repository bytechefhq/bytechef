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

package com.bytechef.platform.data.table.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class NewDataTableFileTest {

    @Test
    void testMissingTextsAreRefused() {
        assertRefused(null, "cat.png", "image/png", "columnName");
        assertRefused("photo", null, "image/png", "name");
        assertRefused("photo", "cat.png", null, "mimeType");
    }

    private static void assertRefused(String columnName, String name, String mimeType, String fieldName) {
        assertThatThrownBy(() -> new NewDataTableFile(1, 0, columnName, name, mimeType, true, 7, 9))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("'" + fieldName + "' must not be null");
    }
}
